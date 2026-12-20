package jr.brian.thorsm.data.install

import android.os.Environment
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.apps.AppKeep
import jr.brian.thorsm.data.conf.AppsListParser
import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.conf.ConfKeyValue
import jr.brian.thorsm.data.conf.ConfKeys
import jr.brian.thorsm.data.conf.PcBackupConf
import jr.brian.thorsm.data.conf.PcBackupValues
import jr.brian.thorsm.data.conf.WatchList
import jr.brian.thorsm.data.conf.WatchListParser
import jr.brian.thorsm.data.games.GamesConf
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ConfKey
import jr.brian.thorsm.data.profile.ConfSwitch
import jr.brian.thorsm.data.profile.KeyedValue
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.StatusFormat
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.data.script.releasePackage
import jr.brian.thorsm.domain.InstalledVersion
import jr.brian.thorsm.domain.SkipMenu
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * One profile's version folders under /sdcard/Download/<install folder> (Download/AynRamScript), read and edited
 * through all-files access. One per profile.
 *
 * Shared storage is case-insensitive, so a manual install at Download/AYNRAMSCRIPT is the same folder as the install
 * root. Its files sit directly in the root and it shows up as the profile's legacy folder ([LEGACY_FOLDER] for
 * AynRamScript, never deleted by the app); the managed versions are its subfolders.
 */
class VersionFolders(
    private val io: CoroutineDispatcher,
    /** The script these folders hold. */
    val profile: ScriptProfile = AynRamScriptProfile,
    /**
     * The version a folder was updated to from the script's own menu (`VersionLabels.read`), or null; blocking. Such a
     * folder shows that version, not the one in its name.
     */
    private val versionLabel: (String) -> String? = { null },
    /** Shared storage's Download folder; a test passes its own. */
    private val downloadDir: () -> File = { File(Environment.getExternalStorageDirectory(), DOWNLOAD_DIR) },
) {
    private val runtime = profile.runtime
    private val config = profile.config
    private val legacyFolder = profile.legacyFolder

    /**
     * The install root under its real on-disk name. When a manual Download/AYNRAMSCRIPT exists it is the same folder,
     * and using the name as stored keeps paths consistent (path checks and MediaProvider compare them as written).
     */
    val root: File
        get() {
            val download = downloadDir()
            val existing = download.listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty()
            return File(download, rootName(existing, profile.installDir))
        }

    fun hasAccess(): Boolean = Environment.isExternalStorageManager()

    /** Shared storage's Download folder, as the app reaches it ([SHELL_DOWNLOAD] to the root shell). */
    val download: File get() = downloadDir()

    /** The version folder [name]. Names come from [scan] or an install, so one that fails [ShellSafe.isSafeName] is a bug. */
    fun folder(name: String): File = if (name == legacyFolder) root else File(root, requireSafe(name))

    /** The install root as the root shell sees it, e.g. `/sdcard/Download/AYNRAMSCRIPT`. Blocking. */
    val shellRoot: String get() = "$SHELL_DOWNLOAD/${requireSafe(root.name)}"

    /** [name] as the root shell and Run script as Root see it, e.g. `/sdcard/Download/AYNRAMSCRIPT/8.4-16gb`. */
    fun shellPath(name: String): String = shellPath(root.name, name, legacyFolder)

    suspend fun scan(): List<InstalledVersion> = withContext(io) {
        val dirs = root.listFiles()?.filter { it.isDirectory && File(it, profile.entry).isFile }.orEmpty()
            .filter { dir ->
                ShellSafe.isSafeName(dir.name).also { safe ->
                    if (!safe) AppLog.w(TAG) { "ignored folder ${dir.name}: not a safe folder name" }
                }
            }
        val managed = dirs.map { read(it.name, it) }
        val legacy = if (legacyFolder != null && File(root, profile.entry).isFile) listOf(read(legacyFolder, root)) else emptyList()
        (managed + legacy).sortedWith(compareByDescending<InstalledVersion> { versionKey(it.tag) }.thenBy { it.folderName })
    }

    private fun read(name: String, dir: File): InstalledVersion {
        val (tag, pkg) = if (name == legacyFolder) {
            (valueOf(dir, runtime.version) ?: name) to profile.releasePackage(valueOf(dir, runtime.variant))
        } else {
            InstalledVersion.splitFolderName(name, profile)
        }
        val label = if (name == legacyFolder) null else versionLabel(name)
        return InstalledVersion(
            folderName = name,
            tag = label ?: tag,
            pkg = pkg,
            shellPath = shellPath(name),
            status = readText(File(dir, profile.status.file))?.let(::parseStatus),
            fingerprints = runtime.fingerprintFiles.map { md5(File(dir, it)) },
            hasConf = config != null && File(dir, config.file).isFile,
            installedAtMillis = File(dir, profile.entry).lastModified(),
            updatedFrom = tag.takeIf { label != null },
        )
    }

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
            require(folder != legacyFolder) { "the manual install is not managed by the app" }
            val dir = folder(folder)
            require(dir.parentFile == root) { "not a version folder: $dir" }
            check(dir.deleteRecursively()) { "could not delete $dir" }
        }
    }

    /** How many bytes the files in version folder [folder] take, or 0 when it can't be read. */
    suspend fun sizeOf(folder: String): Long = withContext(io) {
        runCatching { folder(folder).walkTopDown().filter { it.isFile }.sumOf { it.length() } }
            .onFailure { e -> AppLog.w(TAG, e) { "could not measure $folder" } }
            .getOrDefault(0L)
    }

    /** Copies the settings file (dropcache.conf) from [from] to [to]. */
    suspend fun copyConf(from: String, to: String): Result<Unit> = withContext(io) {
        runCatching {
            val file = requireNotNull(config) { "${profile.id} has no settings file" }.file
            File(folder(from), file).copyTo(File(folder(to), file), overwrite = true)
            Unit
        }
    }

    /** [folder]'s control script takes the argument that skips the script's window ([SkipMenu.supported]). */
    suspend fun takesWindowSkip(folder: String): Boolean {
        val skip = profile.windowSkip ?: return false
        return SkipMenu.supported(skip, readFile(folder, profile.entry))
    }

    /** [folder]'s settings file turns the script's window off for every start ([SkipMenu.offInSettings]). */
    suspend fun windowOffInSettings(folder: String): Boolean =
        SkipMenu.offInSettings(profile.windowSkip, config?.let { readFile(folder, it.file) })

    /** The version [folder]'s files say they are (the runtime version line, `VERSION=0.1.7`); null when they don't. */
    suspend fun scriptVersion(folder: String): String? = withContext(io) { valueOf(folder(folder), runtime.version) }

    /** [folder]'s version knows [switch]: the file its `since` line belongs in has that line. */
    suspend fun knows(folder: String, switch: ConfSwitch): Boolean = knows(folder, switch.since)

    /** [folder]'s copy of [value]'s file has its line: how a feature tells versions that have it from older ones. */
    suspend fun knows(folder: String, value: KeyedValue): Boolean = withContext(io) { valueOf(folder(folder), value) != null }

    /** [switch] in [folder]'s settings file: on unless the file turns it off ([ConfEditor.isOn]). */
    suspend fun switchOn(folder: String, switch: ConfSwitch): Boolean =
        ConfEditor.isOn(config?.let { readFile(folder, it.file) }, switch)

    /**
     * Turns [switch] [on] or off in [folder]'s settings file ([ConfEditor.withSwitch]), keeping every other line.
     * Without the file, turning it off starts one from the example (or empty); turning it on needs no file.
     */
    suspend fun writeSwitch(folder: String, switch: ConfSwitch, on: Boolean): Result<Unit> = withContext(io) {
        runCatching {
            val spec = requireNotNull(config) { "${profile.id} has no settings file" }
            val dir = folder(folder)
            val conf = File(dir, spec.file)
            val base = when {
                conf.isFile -> conf.readText()
                on -> return@runCatching
                else -> spec.example?.let { readText(File(dir, it)) }.orEmpty()
            }
            writeAtomically(conf, ConfEditor.withSwitch(base, switch, on))
        }
    }

    /** The apps in [folder]'s dropcache.conf, or the script's default when it has no APPS line. */
    suspend fun watchedApps(folder: String): List<String> =
        config?.let { readFile(folder, it.file) }?.let(ConfEditor::apps) ?: listOf(ConfEditor.DEFAULT_APP)

    /** Writes the APPS line into [folder]'s dropcache.conf, starting it from dropcache.conf.example when missing. */
    suspend fun writeWatchedApps(folder: String, apps: List<String>): Result<Unit> = withContext(io) {
        runCatching {
            val dir = folder(folder)
            val spec = requireNotNull(config) { "${profile.id} has no settings file" }
            val conf = File(dir, spec.file)
            val base = readText(conf) ?: spec.example?.let { readText(File(dir, it)) }.orEmpty()
            conf.writeText(ConfEditor.withApps(base, apps))
        }
    }

    suspend fun installedApps(folder: String): List<String> =
        profile.appsListFile?.let { readFile(folder, it) }?.let(AppsListParser::parse).orEmpty()

    /**
     * [folder]'s watch list, from its settings file or, without one, the example (the file the script then reads).
     * Null when the profile has no watch list or the folder has neither file.
     */
    suspend fun watchList(folder: String): WatchList? = withContext(io) {
        val spec = profile.watchList ?: return@withContext null
        settingsFile(folder(folder))?.let(::readText)?.let { WatchListParser.parse(it, spec) }
    }

    /** The settings text the script reads in [folder]: its settings file, else the example. Null with neither. */
    suspend fun settingsText(folder: String): String? = withContext(io) { settingsFile(folder(folder))?.let(::readText) }

    private fun settingsFile(dir: File): File? =
        config?.let { File(dir, it.file) }?.takeIf { it.isFile } ?: config?.example?.let { File(dir, it) }

    /** Sets the watch list's enabled line in [folder]'s settings file to [ids]; see [editSettings]. */
    suspend fun writeWatchList(folder: String, ids: List<String>): Result<Unit> = withContext(io) {
        runCatching {
            val spec = requireNotNull(profile.watchList) { "${profile.id} has no watch list" }
            // Empty means every item to the script, so an empty choice would turn them all on.
            require(ids.isNotEmpty() || !spec.emptyMeansAll) { "nothing to enable" }
            editSettings(folder) { WatchListParser.withEnabled(it, spec, ids) }
        }
    }

    /**
     * Sets [emulator]'s games line in [folder]'s settings file to [ticked], keeping keys of games [listed] doesn't have
     * ([GamesConf.withChosen]); see [editSettings]. Fails, writing nothing, when nothing is ticked.
     */
    suspend fun writeGames(folder: String, emulator: String, ticked: List<String>, listed: Set<String>): Result<Unit> =
        withContext(io) {
            runCatching {
                val spec = requireNotNull(profile.games) { "${profile.id} has no games choice" }
                editSettings(folder) { GamesConf.withChosen(it, spec, emulator, ticked, listed) }
            }
        }

    /**
     * The PC backup settings [folder]'s version reads (its settings file, else the example); null when the profile
     * has none or that version doesn't know them (no `since` line).
     */
    suspend fun pcBackup(folder: String): PcBackupValues? = withContext(io) {
        val spec = profile.pcBackup ?: return@withContext null
        val dir = folder(folder)
        if (valueOf(dir, spec.since) == null) return@withContext null
        PcBackupConf.read(settingsFile(dir)?.let(::readText), spec)
    }

    /** Sets the PC size cap in [folder]'s settings file to [mb]; see [editSettings]. */
    suspend fun writePcSizeMb(folder: String, mb: Int): Result<Unit> = withContext(io) {
        runCatching {
            val spec = requireNotNull(profile.pcBackup) { "${profile.id} has no PC backup settings" }
            editSettings(folder) { PcBackupConf.withSizeMb(it, spec, mb) }
        }
    }

    /**
     * How many app backups [folder]'s version keeps per app (its settings file, else the default); null when the
     * profile has no app backups or that version doesn't know them (no `since` line).
     */
    suspend fun appKeep(folder: String): Int? = withContext(io) {
        val spec = profile.appBackups ?: return@withContext null
        val dir = folder(folder)
        if (valueOf(dir, spec.since) == null) return@withContext null
        AppKeep.of(settingsFile(dir)?.let(::readText), spec)
    }

    /** Sets how many app backups [folder]'s settings file keeps per app to [count]; see [editSettings]. */
    suspend fun writeAppKeep(folder: String, count: Int): Result<Unit> = withContext(io) {
        runCatching {
            val spec = requireNotNull(profile.appBackups) { "${profile.id} has no app backups" }
            editSettings(folder) { AppKeep.with(it, spec, count) }
        }
    }

    /** The profile's generic settings [folder]'s version knows, as its settings file (else the example) has them. */
    suspend fun confKeys(folder: String): List<ConfKeyValue> = withContext(io) {
        val spec = config ?: return@withContext emptyList()
        val dir = folder(folder)
        ConfKeys.read(settingsFile(dir)?.let(::readText), spec.example?.let { readText(File(dir, it)) }, spec.keys)
    }

    /** Sets [key] to [value] in [folder]'s settings file; see [editSettings]. */
    suspend fun writeConfKey(folder: String, key: ConfKey, value: String): Result<Unit> = withContext(io) {
        runCatching { editSettings(folder) { ConfKeys.withValue(it, key, value) } }
    }

    /** Rewrites [folder]'s settings file as [edit] makes it (save sync's lines, which change several at once); see [editSettings]. */
    suspend fun writeSettings(folder: String, edit: (String) -> String): Result<Unit> = withContext(io) {
        runCatching { editSettings(folder, edit) }
    }

    /** Sets whether games with Steam Cloud are backed up in [folder]'s settings file; see [editSettings]. */
    suspend fun writePcSteamCloud(folder: String, backup: Boolean): Result<Unit> = withContext(io) {
        runCatching {
            val spec = requireNotNull(profile.pcBackup) { "${profile.id} has no PC backup settings" }
            editSettings(folder) { PcBackupConf.withSteamCloud(it, spec, backup) }
        }
    }

    /**
     * Writes [text] as [name] in [folder], one of the profile's user files (a request the script reads, like
     * savescript_move_request.txt), through a temporary file and a rename like the settings file.
     */
    suspend fun writeUserFile(folder: String, name: String, text: String): Result<Unit> = withContext(io) {
        runCatching {
            require(name in profile.userFiles) { "$name is not one of ${profile.id}'s user files" }
            writeAtomically(File(folder(folder), name), text)
        }
    }

    /**
     * Rewrites [folder]'s settings file as [edit] makes it. Without the file, it starts as a copy of the example, so
     * every comment and item line comes along and only the edited line differs. Fails rather than write a file with no
     * item lines, which the script would read instead of the example.
     */
    private fun editSettings(folder: String, edit: (String) -> String) {
        val files = requireNotNull(config) { "${profile.id} has no settings file" }
        val dir = folder(folder)
        val conf = File(dir, files.file)
        val base = when {
            conf.isFile -> conf.readText()
            else -> {
                val example = files.example?.let { File(dir, it) }?.takeIf { it.isFile }
                requireNotNull(example) { "${files.file} and its example are both missing" }.readText()
            }
        }
        writeAtomically(conf, edit(base))
        // The watcher reloads when the file's modified time or size changes. On shared storage the renamed file kept
        // the time of an earlier save, so a change of the same size could go unseen: set it explicitly.
        if (!conf.setLastModified(System.currentTimeMillis())) {
            AppLog.w(TAG) { "could not set the modified time of $conf" }
        }
    }

    /**
     * Writes [file] through a temporary file next to it and a rename, so a script reading it while it is written sees
     * the old or the new text, never half of it. Falls back to a plain write where the temporary file can't be
     * created or the rename is refused: a folder AynRamScript 9.4 has locked is read-only, but its settings file isn't.
     */
    private fun writeAtomically(file: File, text: String) {
        val temp = File(file.parentFile, tempName(file.name))
        val written = runCatching { temp.writeText(text) }
            .onFailure { e -> AppLog.w(TAG, e) { "could not write $temp; writing $file in place" } }
            .isSuccess
        if (written && temp.renameTo(file)) return
        if (written) AppLog.w(TAG) { "rename to $file refused; writing it in place" }
        temp.delete()
        file.writeText(text)
    }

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
        private const val TEMP_SUFFIX = ".tmp"

        /** Name used for a manual install at Download/AYNRAMSCRIPT. */
        val LEGACY_FOLDER: String = requireNotNull(AynRamScriptProfile.legacyFolder)
        private const val DOWNLOAD_DIR = "Download"
        /** Shared storage's Download folder as the root shell names it. */
        const val SHELL_DOWNLOAD = "/sdcard/Download"

        /**
         * The install root's name on disk: an existing folder in Download that matches [installDir] in any case (a
         * manual Download/AYNRAMSCRIPT is the same folder on case-insensitive shared storage), else [installDir].
         */
        fun rootName(existingDirs: List<String>, installDir: String): String =
            existingDirs.firstOrNull { it.equals(installDir, ignoreCase = true) } ?: installDir

        /**
         * [name] under the install root [rootName] as the root shell sees it; [legacyFolder] is the root itself. Both
         * names must pass [ShellSafe.isSafeName].
         */
        fun shellPath(rootName: String, name: String, legacyFolder: String? = LEGACY_FOLDER): String {
            val rootPath = "$SHELL_DOWNLOAD/${requireSafe(rootName)}"
            return if (name == legacyFolder) rootPath else "$rootPath/${requireSafe(name)}"
        }

        private fun requireSafe(name: String): String =
            name.also { require(ShellSafe.isSafeName(it)) { "not a safe folder name: $it" } }

        /** The temporary file ThorSM writes [name] through ([writeAtomically]), next to it. */
        fun tempName(name: String): String = ".$name$TEMP_SUFFIX"

        /** Sorts tags like 8.10 after 8.9. */
        fun versionKey(tag: String): String =
            tag.split('.', '-').joinToString(".") { part -> part.toIntOrNull()?.let { "%06d".format(it) } ?: part }
    }
}
