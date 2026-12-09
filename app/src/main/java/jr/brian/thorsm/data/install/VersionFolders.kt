package jr.brian.thorsm.data.install

import android.os.Environment
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.conf.AppsListParser
import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.KeyedValue
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.StatusFormat
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.di.IoDispatcher
import jr.brian.thorsm.domain.InstalledVersion
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The version folders under /sdcard/Download/AynRamScript, read and edited through all-files access.
 *
 * Shared storage is case-insensitive, so a manual install at Download/AYNRAMSCRIPT is the same folder as the install
 * root. Its files sit directly in the root and it shows up as [LEGACY_FOLDER] (never deleted by the app); the managed
 * versions are its subfolders.
 */
@Singleton
class VersionFolders @Inject constructor(@param:IoDispatcher private val io: CoroutineDispatcher) {
    /** The script these folders hold. */
    val profile: ScriptProfile = AynRamScriptProfile
    private val runtime = profile.runtime
    private val config = requireNotNull(profile.config)

    /**
     * The install root under its real on-disk name. When a manual Download/AYNRAMSCRIPT exists it is the same folder,
     * and using the name as stored keeps paths consistent (path checks and MediaProvider compare them as written).
     */
    val root: File
        get() {
            val download = File(Environment.getExternalStorageDirectory(), DOWNLOAD_DIR)
            val existing = download.listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty()
            return File(download, rootName(existing, profile.installDir))
        }

    fun hasAccess(): Boolean = Environment.isExternalStorageManager()

    /** The version folder [name]. Names come from [scan] or an install, so one that fails [ShellSafe.isSafeName] is a bug. */
    fun folder(name: String): File = if (name == LEGACY_FOLDER) root else File(root, requireSafe(name))

    /** [name] as the root shell and Run script as Root see it, e.g. `/sdcard/Download/AYNRAMSCRIPT/8.4-16gb`. */
    fun shellPath(name: String): String = shellPath(root.name, name)

    suspend fun scan(): List<InstalledVersion> = withContext(io) {
        val dirs = root.listFiles()?.filter { it.isDirectory && File(it, profile.entry).isFile }.orEmpty()
            .filter { dir ->
                ShellSafe.isSafeName(dir.name).also { safe ->
                    if (!safe) AppLog.w(TAG) { "ignored folder ${dir.name}: not a safe folder name" }
                }
            }
        val managed = dirs.map { read(it.name, it) }
        val legacy = if (File(root, profile.entry).isFile) listOf(read(LEGACY_FOLDER, root)) else emptyList()
        (managed + legacy).sortedWith(compareByDescending<InstalledVersion> { versionKey(it.tag) }.thenBy { it.folderName })
    }

    private fun read(name: String, dir: File): InstalledVersion {
        val (tag, pkg) = if (name == LEGACY_FOLDER) {
            legacyTag(dir) to ScriptPackage.fromKey(valueOf(dir, runtime.variant))
        } else {
            InstalledVersion.splitFolderName(name)
        }
        return InstalledVersion(
            folderName = name,
            tag = tag,
            pkg = pkg,
            shellPath = shellPath(name),
            status = readText(File(dir, profile.status.file))?.let(::parseStatus),
            bodyMd5 = md5(File(dir, runtime.fingerprintFiles[0])),
            tuningMd5 = md5(File(dir, runtime.fingerprintFiles[1])),
            hasConf = File(dir, config.file).isFile,
            installedAtMillis = File(dir, profile.entry).lastModified(),
        )
    }

    private fun legacyTag(dir: File): String = valueOf(dir, runtime.version) ?: LEGACY_FOLDER

    /** [value]'s `KEY=` line in [dir]'s copy of its file. */
    private fun valueOf(dir: File, value: KeyedValue?): String? {
        if (value == null) return null
        return readText(File(dir, value.file))?.lineSequence()?.firstOrNull { it.startsWith("${value.key}=") }
            ?.substringAfter('=')?.trim()
    }

    private fun parseStatus(text: String): StatusFile? = when (profile.status.format) {
        StatusFormat.AYNRAMSCRIPT -> StatusFile.parse(text)
    }

    suspend fun readFile(folder: String, fileName: String): String? = withContext(io) { readText(File(folder(folder), fileName)) }

    /** The first of [fileNames] that exists in [folder], or null when it has none of them. */
    suspend fun firstExisting(folder: String, fileNames: List<String>): String? = withContext(io) {
        val dir = folder(folder)
        fileNames.firstOrNull { File(dir, it).isFile }
    }

    suspend fun statusOf(folder: String): StatusFile? = readFile(folder, profile.status.file)?.let(::parseStatus)

    suspend fun delete(folder: String): Result<Unit> = withContext(io) {
        runCatching {
            require(folder != LEGACY_FOLDER) { "the manual install is not managed by the app" }
            val dir = folder(folder)
            require(dir.parentFile == root) { "not a version folder: $dir" }
            check(dir.deleteRecursively()) { "could not delete $dir" }
        }
    }

    /** Copies the settings file (dropcache.conf) from [from] to [to]. */
    suspend fun copyConf(from: String, to: String): Result<Unit> = withContext(io) {
        runCatching {
            File(folder(from), config.file).copyTo(File(folder(to), config.file), overwrite = true)
            Unit
        }
    }

    /** The apps in [folder]'s dropcache.conf, or the script's default when it has no APPS line. */
    suspend fun watchedApps(folder: String): List<String> =
        readFile(folder, config.file)?.let(ConfEditor::apps) ?: listOf(ConfEditor.DEFAULT_APP)

    /** Writes the APPS line into [folder]'s dropcache.conf, starting it from dropcache.conf.example when missing. */
    suspend fun writeWatchedApps(folder: String, apps: List<String>): Result<Unit> = withContext(io) {
        runCatching {
            val dir = folder(folder)
            val conf = File(dir, config.file)
            val base = readText(conf) ?: config.example?.let { readText(File(dir, it)) }.orEmpty()
            conf.writeText(ConfEditor.withApps(base, apps))
        }
    }

    suspend fun installedApps(folder: String): List<String> =
        profile.appsListFile?.let { readFile(folder, it) }?.let(AppsListParser::parse).orEmpty()

    private fun readText(file: File): String? =
        if (!file.isFile) {
            null
        } else {
            runCatching { file.readText() }.onFailure { AppLog.w(TAG, it) { "cannot read $file" } }.getOrNull()
        }

    private fun md5(file: File): String? = if (!file.isFile) null else runCatching {
        val digest = MessageDigest.getInstance(MD5)
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    companion object {
        private const val TAG = "VersionFolders"
        private const val MD5 = "MD5"
        private const val BUFFER_SIZE = 64 * 1024

        /** Name used for a manual install at Download/AYNRAMSCRIPT. */
        val LEGACY_FOLDER: String = requireNotNull(AynRamScriptProfile.legacyFolder)
        private const val DOWNLOAD_DIR = "Download"
        private const val SHELL_DOWNLOAD = "/sdcard/Download"

        /**
         * The install root's name on disk: an existing folder in Download that matches [installDir] in any case (a
         * manual Download/AYNRAMSCRIPT is the same folder on case-insensitive shared storage), else [installDir].
         */
        fun rootName(existingDirs: List<String>, installDir: String): String =
            existingDirs.firstOrNull { it.equals(installDir, ignoreCase = true) } ?: installDir

        /** [name] under the install root [rootName] as the root shell sees it. Both must pass [ShellSafe.isSafeName]. */
        fun shellPath(rootName: String, name: String): String {
            val rootPath = "$SHELL_DOWNLOAD/${requireSafe(rootName)}"
            return if (name == LEGACY_FOLDER) rootPath else "$rootPath/${requireSafe(name)}"
        }

        private fun requireSafe(name: String): String =
            name.also { require(ShellSafe.isSafeName(it)) { "not a safe folder name: $it" } }

        /** Sorts tags like 8.10 after 8.9. */
        fun versionKey(tag: String): String =
            tag.split('.', '-').joinToString(".") { part -> part.toIntOrNull()?.let { "%06d".format(it) } ?: part }
    }
}
