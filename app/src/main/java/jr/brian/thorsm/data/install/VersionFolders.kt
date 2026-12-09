package jr.brian.thorsm.data.install

import android.os.Environment
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.conf.AppsListParser
import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.script.ScriptFiles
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

    /**
     * The install root under its real on-disk name. When a manual Download/AYNRAMSCRIPT exists it is the same folder,
     * and using the name as stored keeps paths consistent (path checks and MediaProvider compare them as written).
     */
    val root: File
        get() {
            val download = File(Environment.getExternalStorageDirectory(), DOWNLOAD_DIR)
            val existing = download.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(ROOT_NAME, ignoreCase = true) }
            return existing ?: File(download, ROOT_NAME)
        }

    fun hasAccess(): Boolean = Environment.isExternalStorageManager()

    /** The version folder [name]. Names come from [scan] or an install, so one that fails [ShellSafe.isSafeName] is a bug. */
    fun folder(name: String): File = if (name == LEGACY_FOLDER) root else File(root, requireSafe(name))

    /** [name] as the root shell and Run script as Root see it, e.g. `/sdcard/Download/AYNRAMSCRIPT/8.4-16gb`. */
    fun shellPath(name: String): String = shellPath(root.name, name)

    suspend fun scan(): List<InstalledVersion> = withContext(io) {
        val dirs = root.listFiles()?.filter { it.isDirectory && File(it, ScriptFiles.CTL).isFile }.orEmpty()
            .filter { dir ->
                ShellSafe.isSafeName(dir.name).also { safe ->
                    if (!safe) AppLog.w(TAG) { "ignored folder ${dir.name}: not a safe folder name" }
                }
            }
        val managed = dirs.map { read(it.name, it) }
        val legacy = if (File(root, ScriptFiles.CTL).isFile) listOf(read(LEGACY_FOLDER, root)) else emptyList()
        (managed + legacy).sortedWith(compareByDescending<InstalledVersion> { versionKey(it.tag) }.thenBy { it.folderName })
    }

    private fun read(name: String, dir: File): InstalledVersion {
        val (tag, pkg) = if (name == LEGACY_FOLDER) {
            legacyTag(dir) to ScriptPackage.fromKey(valueOf(File(dir, ScriptFiles.TUNING), TUNING_KEY))
        } else {
            InstalledVersion.splitFolderName(name)
        }
        return InstalledVersion(
            folderName = name,
            tag = tag,
            pkg = pkg,
            shellPath = shellPath(name),
            status = readText(File(dir, ScriptFiles.STATUS))?.let(StatusFile::parse),
            bodyMd5 = md5(File(dir, ScriptFiles.BODY)),
            tuningMd5 = md5(File(dir, ScriptFiles.TUNING)),
            hasConf = File(dir, ScriptFiles.CONF).isFile,
            installedAtMillis = File(dir, ScriptFiles.CTL).lastModified(),
        )
    }

    private fun legacyTag(dir: File): String = valueOf(File(dir, ScriptFiles.BODY), VERSION_KEY) ?: LEGACY_FOLDER

    private fun valueOf(file: File, key: String): String? =
        readText(file)?.lineSequence()?.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.trim()

    suspend fun readFile(folder: String, fileName: String): String? = withContext(io) { readText(File(folder(folder), fileName)) }

    /** The first of [fileNames] that exists in [folder], or null when it has none of them. */
    suspend fun firstExisting(folder: String, fileNames: List<String>): String? = withContext(io) {
        val dir = folder(folder)
        fileNames.firstOrNull { File(dir, it).isFile }
    }

    suspend fun statusOf(folder: String): StatusFile? = readFile(folder, ScriptFiles.STATUS)?.let(StatusFile::parse)

    suspend fun delete(folder: String): Result<Unit> = withContext(io) {
        runCatching {
            require(folder != LEGACY_FOLDER) { "the manual install is not managed by the app" }
            val dir = folder(folder)
            require(dir.parentFile == root) { "not a version folder: $dir" }
            check(dir.deleteRecursively()) { "could not delete $dir" }
        }
    }

    /** Copies dropcache.conf from [from] to [to]. */
    suspend fun copyConf(from: String, to: String): Result<Unit> = withContext(io) {
        runCatching {
            File(folder(from), ScriptFiles.CONF).copyTo(File(folder(to), ScriptFiles.CONF), overwrite = true)
            Unit
        }
    }

    /** The apps in [folder]'s dropcache.conf, or the script's default when it has no APPS line. */
    suspend fun watchedApps(folder: String): List<String> =
        readFile(folder, ScriptFiles.CONF)?.let(ConfEditor::apps) ?: listOf(ConfEditor.DEFAULT_APP)

    /** Writes the APPS line into [folder]'s dropcache.conf, starting it from dropcache.conf.example when missing. */
    suspend fun writeWatchedApps(folder: String, apps: List<String>): Result<Unit> = withContext(io) {
        runCatching {
            val dir = folder(folder)
            val conf = File(dir, ScriptFiles.CONF)
            val base = readText(conf) ?: readText(File(dir, ScriptFiles.CONF_EXAMPLE)).orEmpty()
            conf.writeText(ConfEditor.withApps(base, apps))
        }
    }

    suspend fun installedApps(folder: String): List<String> =
        readFile(folder, ScriptFiles.APPS)?.let(AppsListParser::parse).orEmpty()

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
        private const val VERSION_KEY = "VERSION"
        private const val TUNING_KEY = "TUNING"

        /** Name used for a manual install at Download/AYNRAMSCRIPT. */
        const val LEGACY_FOLDER = "AYNRAMSCRIPT"
        private const val DOWNLOAD_DIR = "Download"
        private const val ROOT_NAME = "AynRamScript"
        private const val SHELL_DOWNLOAD = "/sdcard/Download"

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
