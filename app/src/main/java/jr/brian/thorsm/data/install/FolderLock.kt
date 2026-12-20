package jr.brian.thorsm.data.install

import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.profile.LockSpec
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.CommandLines
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * The folder a script's lock state file names ([LockSpec.stateFile]). Its first line is `<uid:gid> <mode> <folder>`,
 * the folder as the script saw it (`/sdcard/Download/...`); the lines after it are the files' old owners and modes.
 */
object LockState {
    private val FIELDS = Regex("""\s+""")
    private const val FIELD_COUNT = 3
    private const val SDCARD = "/sdcard/"
    private const val SEPARATOR = '/'

    /** The same internal storage under the other names a shell may use for it. */
    private val STORAGE_ALIASES = listOf("/storage/emulated/0/", "/data/media/0/")

    /** The locked folder as `/sdcard/...`, or null when [text] names none (no file, or an empty one). */
    fun lockedPath(text: String?): String? {
        val first = text?.lineSequence()?.firstOrNull()?.trim().orEmpty()
        val fields = first.split(FIELDS, limit = FIELD_COUNT)
        if (fields.size < FIELD_COUNT) return null
        return normalize(fields[2]).takeIf { it.startsWith(SEPARATOR) }
    }

    /** [path] under `/sdcard/` when it is on the internal storage, without a trailing `/`. */
    fun normalize(path: String): String {
        val trimmed = path.trim().trimEnd(SEPARATOR)
        val alias = STORAGE_ALIASES.firstOrNull { trimmed.startsWith(it) } ?: return trimmed
        return SDCARD + trimmed.removePrefix(alias)
    }

    /** Shared storage ignores case, so Download/AYNRAMSCRIPT and Download/AynRamScript are one folder. */
    fun sameFolder(a: String, b: String): Boolean = normalize(a).equals(normalize(b), ignoreCase = true)
}

/** A folder ThorSM has to change is locked by the script ([LockSpec]), and unlocking it didn't work. */
class FolderLockedException(folder: String, cause: Throwable? = null) : IOException("$folder is locked by the script", cause)

/**
 * The script's lock on one of [folders]' version folders ([LockSpec]): which folder it is, and lifting it before ThorSM
 * deletes, reinstalls or rewrites a version. Locking the install root (a hand-unpacked Download/AYNRAMSCRIPT is the same
 * folder) blocks every version in it, so that counts too. The folder stays unlocked afterwards; the next start with the
 * lock argument locks it again.
 *
 * `unlock` runs only from the installed copy of the control script in the runtime folder (/data/local/tmp), never from
 * a file in a version folder. Any app can rewrite a folder's files before the script locks it (9.4 locks a folder even
 * when it refused that folder's files), so a locked folder's control script is not to be trusted. The installed copy is
 * where only root and the shell can write, and the script already runs it as root on every start and notification tap.
 * The command is global: it unlocks whatever the state file names. The [LockSpec.since] line in the installed copy
 * only tells a version that knows `unlock` from an older one; it is not a trust check.
 */
class FolderLock(
    private val spec: LockSpec,
    private val root: RootCommands,
    private val folders: VersionFolders,
    private val io: CoroutineDispatcher,
) {
    private val _lockedFolder = MutableStateFlow<String?>(null)

    /**
     * The version folder the script has locked, by its folder name (the legacy name for the install root), as of the
     * last [refresh]; null when none of this profile's folders is locked, or before root has been asked.
     */
    val lockedFolder: StateFlow<String?> = _lockedFolder.asStateFlow()

    /** Reads the state file as root and updates [lockedFolder]. The locked path (any folder), or null with none. */
    suspend fun refresh(): Result<String?> {
        val path = root.readFile(spec.stateFile).map(LockState::lockedPath).getOrElse { return Result.failure(it) }
        _lockedFolder.value = path?.let { folderOf(it) }
        return Result.success(path)
    }

    /**
     * Unlocks [folder] when the script has locked it or the install root. Succeeds when nothing needed unlocking, or
     * without root (nothing can tell then; a write to a locked folder fails on its own). Fails with
     * [FolderLockedException] when the lock stays.
     */
    suspend fun unlockFor(folder: String): Result<Unit> {
        if (!root.isAvailable()) return Result.success(Unit)
        val path = refresh().getOrElse { e ->
            AppLog.w(TAG, e) { "cannot read ${spec.stateFile}; changing $folder as it is" }
            return Result.success(Unit)
        }
        if (path == null || !covers(path, folder)) return Result.success(Unit)
        if (!installedKnowsUnlock()) {
            AppLog.w(TAG) { "$path is locked, but the installed ${folders.profile.entry} has no ${spec.unlock.args} command" }
            return Result.failure(FolderLockedException(folder))
        }
        AppLog.i(TAG) { "unlocking $path before changing $folder" }
        root.exec(unlockLine(folders.profile, spec)).onFailure { e ->
            AppLog.w(TAG, e) { "${spec.unlock.args} failed for $path" }
            return Result.failure(FolderLockedException(folder, e))
        }
        val after = refresh().getOrNull()
        if (after != null && covers(after, folder)) {
            AppLog.w(TAG) { "$after is still locked after ${spec.unlock.args}" }
            return Result.failure(FolderLockedException(folder))
        }
        return Result.success(Unit)
    }

    /** Runs [block], a change to [folder], once [unlockFor] lifted the lock; its failure without running [block] otherwise. */
    suspend fun <T> withUnlocked(folder: String, block: suspend () -> Result<T>): Result<T> =
        unlockFor(folder).fold(onSuccess = { block() }, onFailure = { Result.failure(it) })

    /** The installed control script has the [LockSpec.since] line, read as root: it is a version that knows `unlock`. */
    private suspend fun installedKnowsUnlock(): Boolean =
        root.exec(knowsUnlockLine(folders.profile, spec)).getOrNull()?.trim() == KNOWS

    /** [path] is [folder] or the install root that holds it. */
    private suspend fun covers(path: String, folder: String): Boolean = withContext(io) {
        LockState.sameFolder(path, folders.shellRoot) || LockState.sameFolder(path, folders.shellPath(folder))
    }

    /** The version folder [path] is, by its name on disk; null when it isn't one of this profile's. */
    private suspend fun folderOf(path: String): String? = withContext(io) {
        val shellRoot = folders.shellRoot
        if (LockState.sameFolder(path, shellRoot)) return@withContext folders.profile.legacyFolder
        val rest = LockState.normalize(path).takeIf { it.startsWith("$shellRoot/", ignoreCase = true) }
            ?.substring(shellRoot.length + 1) ?: return@withContext null
        folders.root.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(rest, ignoreCase = true) }
            ?.name?.takeIf(ShellSafe::isSafeName)
    }

    companion object {
        private const val TAG = "FolderLock"
        private const val KNOWS = "yes"

        /** `sh '/data/local/tmp/dropcache_ctl.sh' unlock`: the installed copy in the profile's runtime folder. */
        fun unlockLine(profile: ScriptProfile, spec: LockSpec): String =
            CommandLines.shellLine(profile, spec.unlock, profile.runtime.dir)

        /** Prints [KNOWS] when the installed copy of the entry script, the one [unlockLine] runs, has [LockSpec.since]'s line. */
        fun knowsUnlockLine(profile: ScriptProfile, spec: LockSpec): String =
            "grep -q ${ShellSafe.quote("^${spec.since.key}=")} ${ShellSafe.quote(profile.runtime.path(profile.entry))}" +
                " 2>/dev/null && echo $KNOWS"
    }
}
