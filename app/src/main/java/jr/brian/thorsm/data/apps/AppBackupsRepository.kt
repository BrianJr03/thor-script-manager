package jr.brian.thorsm.data.apps

import android.os.StatFs
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.StatusWarning
import jr.brian.thorsm.data.games.GameNames
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.AppBackupsSpec
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunEnd
import jr.brian.thorsm.data.progress.RunProgressRepository
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.snapshots.SnapshotsFolder
import jr.brian.thorsm.data.snapshots.SnapshotsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** The app list as read, and why it couldn't be made again (null when it was). */
data class AppsRead(val list: AppList?, val error: UiText?)

/** How an app backup ended. */
sealed interface AppBackupResult {
    /** Backed up as [id] (null when SaveScript didn't say), [bytes] on disk when the status line said. */
    data class Done(val id: String?, val bytes: Long?) : AppBackupResult

    data class Failed(val reason: UiText) : AppBackupResult
}

/** `appbackup: <package> backed up (<id>, <bytes> bytes)`. */
private val BACKED_UP = Regex("""backed up \(([^,]+), (\d{1,18}) bytes\)""")

/** How this app backup ended, from its last reading and status line; null while it runs. */
val ProgressRun.appBackupResult: AppBackupResult?
    get() = when (val end = end) {
        null -> null
        is RunEnd.Done -> {
            val backedUp = end.status?.let { BACKED_UP.find(it) }?.groupValues
            AppBackupResult.Done(progress?.id ?: backedUp?.get(1), backedUp?.get(2)?.toLongOrNull())
        }
        else -> AppBackupResult.Failed(end.failure ?: UiText.Res(R.string.app_backups_no_answer))
    }

/**
 * One profile's whole app backups ([AppBackupsSpec]): makes and reads the app list, and backs up an app in the
 * background, following its progress file until it's done. One per profile that has the capability, kept for the app's
 * life, so a backup carries on while the screens change.
 */
class AppBackupsRepository(
    private val folders: VersionFolders,
    private val scripts: ScriptRepository,
    private val snapshots: SnapshotsRepository,
    private val progress: RunProgressRepository,
    private val root: RootCommands,
    private val io: CoroutineDispatcher,
    /** Free bytes on the storage that holds [File]; a test passes its own. */
    private val freeSpace: (File) -> Long? = ::statFsFree,
) {
    private val profile = folders.profile
    val spec: AppBackupsSpec = requireNotNull(profile.appBackups) { "${profile.id} has no app backups" }
    private val listCommand: ScriptCommandSpec = requireNotNull(profile.appListCommand(spec)) { "${profile.id} has no app list" }
    private val backupCommand: ScriptCommandSpec = requireNotNull(profile.appBackupCommand(spec)) { "${profile.id} has no app backup" }
    private val restoreCommand: ScriptCommandSpec = requireNotNull(profile.appRestoreCommand(spec)) { "${profile.id} has no app restore" }

    /** The app restore command's id, to tell its results from other commands'. */
    val restoreCommandId: String get() = restoreCommand.id
    private val listFile: String = requireNotNull(listCommand.outputFile)

    /**
     * The long run started last, while it runs and after it ended until [dismiss] ([RunProgressRepository.run]): an
     * app backup's when [ProgressRun.command] is [RunCommand.APP_BACKUP].
     */
    val run: StateFlow<ProgressRun?> = progress.run

    init {
        // The snapshots list has the new backup before the screens hear it's done, so they read it there.
        progress.beforeEnd(RunCommand.APP_BACKUP) { ended -> if (ended.end is RunEnd.Done) snapshots.refresh(ended.folder, quiet = true) }
    }

    /** [folder]'s version has the app commands (older SaveScript versions don't). */
    suspend fun supported(folder: String): Boolean = folders.knows(folder, spec.since)

    /** [folder]'s last app list, without making it again; null before the first. */
    suspend fun read(folder: String): AppList? {
        val list = folders.readFile(folder, listFile)?.let(AppListParser::parse) ?: return null
        list.skipped.take(MAX_LOGGED_LINES).forEach { line -> AppLog.w(TAG) { "$listFile line ${line.number} skipped: ${line.reason}" } }
        return list
    }

    /**
     * Makes [folder]'s app list again (root: there's no launcher for it), then reads it; the last list comes back with
     * the reason when that fails. Someone opened the picker or pressed Refresh, so a version ThorSM didn't install can
     * ask whether to trust it. No result banner: the picker shows its own.
     */
    suspend fun refresh(folder: String): AppsRead {
        val outcome = if (root.isAvailable()) scripts.run(folder, listCommand, interactive = true) else null
        if (outcome != null && scripts.state.value.lastOutcome == outcome) scripts.clearOutcome()
        val list = read(folder)
        val error = when {
            outcome == null -> UiText.Res(R.string.app_backups_needs_root)
            outcome is CommandOutcome.Failed -> outcome.message
            list == null -> UiText.Res(R.string.app_backups_list_missing, listOf(listFile, profile.name))
            else -> null
        }
        if (error != null) AppLog.w(TAG) { "the app list of $folder wasn't made: $outcome" }
        return AppsRead(list, error)
    }

    /** The app backups in [folder]'s last snapshots list (not made again). */
    suspend fun backups(folder: String): List<AppBackup> = snapshots.read(folder).appBackups

    /** Free bytes where [folder]'s settings keep the backups; null when that can't be told. */
    suspend fun freeBytes(folder: String): Long? = withContext(io) {
        val dest = SnapshotsFolder.of(folders.settingsText(folder), snapshots.spec) ?: return@withContext null
        var dir: File? = File(GameNames.appPath(dest))
        while (dir != null && !dir.isDirectory) dir = dir.parentFile
        dir?.let(freeSpace)
    }

    /**
     * Backs up [request] with [folder]'s version: writes the request file, starts the backup in the background and
     * follows it in [run]. Null when it started; else why not. Ignored (null) while another long run starts or goes on:
     * the run is claimed ([RunProgressRepository.claim]) before anything async.
     */
    suspend fun start(folder: String, request: AppBackupRequest): UiText? {
        if (!progress.claim()) return null
        progress.whileClaimed { writeRequest(folder, request) }?.let { error ->
            progress.release()
            return error
        }
        AppLog.i(TAG) { "backing up ${request.packageName} with $folder (game files ${if (request.keepGameFiles) "kept" else "skipped"})" }
        return progress.start(folder, backupCommand, request.packageName, claimed = true)?.message
    }

    /**
     * Puts [backup] back with [folder]'s version (`apprestore request`) and waits for it: SaveScript reinstalls the
     * app from the backup when it needs to (a downgrade is allowed), backs up an installed app first, then puts back its
     * data, Android/data, obb and permissions. In the background with its progress on the bottom screen
     * ([RunProgressRepository.runCommand]); the result goes on every screen. One long run at a time: the run is
     * claimed before anything async, and while another runs nothing starts and the busy result comes back.
     */
    suspend fun restore(folder: String, backup: AppBackup): CommandOutcome {
        val text = AppRestoreRequest(backup.packageName, backup.id).requestText() ?: return failed(folder, UiText.Res(R.string.app_restore_invalid))
        if (!supported(folder)) return failed(folder, UiText.Res(R.string.app_backups_needs_update, listOf(profile.name)))
        if (!progress.claim()) return failed(folder, StatusWarning.BUSY.advice)
        progress.whileClaimed { writeRequest(folder, text) }?.let { error ->
            progress.release()
            return failed(folder, error)
        }
        AppLog.i(TAG) { "restoring ${backup.packageName} ${backup.id} with $folder" }
        return progress.runCommand(folder, restoreCommand, backup.packageName, claimed = true)
            ?: CommandOutcome.Failed(folder, restoreCommand, UiText.Res(R.string.app_backups_needs_root))
    }

    /** A restore that didn't start, shown like any result. */
    private fun failed(folder: String, reason: UiText): CommandOutcome {
        AppLog.w(TAG) { "the app restore in $folder didn't start" }
        return CommandOutcome.Failed(folder, restoreCommand, reason).also(scripts::showOutcome)
    }

    /** How many backups [folder]'s settings keep per app ([AppKeep]). */
    suspend fun keep(folder: String): Int = AppKeep.of(folders.settingsText(folder), spec)

    /** Writes [request] for [folder]'s version; null when it's written, else why not. */
    private suspend fun writeRequest(folder: String, request: AppBackupRequest): UiText? =
        writeRequest(folder, request.requestText() ?: return UiText.Res(R.string.app_backups_invalid))

    /** Writes the request [text] for [folder]'s version; null when it's written, else why not. */
    private suspend fun writeRequest(folder: String, text: String): UiText? {
        if (!root.isAvailable()) return UiText.Res(R.string.app_backups_needs_root)
        folders.writeUserFile(folder, spec.requestFile, text).onFailure { e ->
            AppLog.w(TAG, e) { "cannot write ${spec.requestFile} in $folder" }
            return UiText.Res(R.string.settings_save_failed, listOf(spec.requestFile, e.message.orEmpty()))
        }
        return null
    }

    /** Picks up a long run that goes on now in [folder], started before ThorSM was opened again. */
    suspend fun resume(folder: String) = progress.resume(folder)

    /** Forgets a run that ended, so its result no longer shows. */
    fun dismiss() = progress.dismiss()

    private companion object {
        const val TAG = "AppBackupsRepository"
        const val MAX_LOGGED_LINES = 10
    }
}

/** Free bytes on the storage that holds [dir], or null when the system won't say. */
private fun statFsFree(dir: File): Long? = runCatching { StatFs(dir.path).availableBytes }.getOrNull()
