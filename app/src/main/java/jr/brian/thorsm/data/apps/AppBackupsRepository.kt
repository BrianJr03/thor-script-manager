package jr.brian.thorsm.data.apps

import android.os.StatFs
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.StatusOutcome
import jr.brian.thorsm.data.games.GameNames
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.AppBackupsSpec
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.data.snapshots.SnapshotsFolder
import jr.brian.thorsm.data.snapshots.SnapshotsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

/**
 * One app backup ThorSM started (or found running): its last [progress] reading, the first reading that had read
 * something ([first], for the time left), and once it ended its [result].
 */
data class AppBackupRun(
    val folder: String,
    val packageName: String,
    /** Seconds since 1970 when ThorSM started it, or when it was found running. */
    val startedAt: Long,
    val progress: AppBackupProgress? = null,
    val first: AppBackupProgress? = null,
    val result: AppBackupResult? = null,
) {
    val running: Boolean get() = result == null

    /** About how many seconds are left; null until the speed is known. */
    val secondsLeft: Long?
        get() {
            val last = progress ?: return null
            val from = first ?: return null
            return if (last.finished) null else AppBackupEta.secondsLeft(from, last)
        }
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
    private val root: RootCommands,
    private val io: CoroutineDispatcher,
    private val scope: CoroutineScope,
    /** Milliseconds since 1970; a test passes its own. */
    private val clock: () -> Long = System::currentTimeMillis,
    /** Free bytes on the storage that holds [File]; a test passes its own. */
    private val freeSpace: (File) -> Long? = ::statFsFree,
) {
    private val profile = folders.profile
    val spec: AppBackupsSpec = requireNotNull(profile.appBackups) { "${profile.id} has no app backups" }
    private val listCommand: ScriptCommandSpec = requireNotNull(profile.appListCommand(spec)) { "${profile.id} has no app list" }
    private val backupCommand: ScriptCommandSpec = requireNotNull(profile.appBackupCommand(spec)) { "${profile.id} has no app backup" }
    private val listFile: String = requireNotNull(listCommand.outputFile)

    private val _run = MutableStateFlow<AppBackupRun?>(null)

    /** The backup started last, while it runs and after it ended until [dismiss]; null before the first. */
    val run: StateFlow<AppBackupRun?> = _run.asStateFlow()
    private var watch: Job? = null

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
     * follows it in [run]. Null when it started; else why not. Ignored (null) while another one runs.
     */
    suspend fun start(folder: String, request: AppBackupRequest): UiText? {
        if (_run.value?.running == true) return null
        val text = request.requestText() ?: return UiText.Res(R.string.app_backups_invalid)
        if (!root.isAvailable()) return UiText.Res(R.string.app_backups_needs_root)
        folders.writeUserFile(folder, spec.requestFile, text).onFailure { e ->
            AppLog.w(TAG, e) { "cannot write ${spec.requestFile} in $folder" }
            return UiText.Res(R.string.settings_save_failed, listOf(spec.requestFile, e.message.orEmpty()))
        }
        val baseline = folders.statusOf(folder)
        val startedAt = clock() / MS_PER_S
        AppLog.i(TAG) { "backing up ${request.packageName} with $folder (game files ${if (request.keepGameFiles) "kept" else "skipped"})" }
        scripts.runInBackground(folder, backupCommand)?.let { return it.message }
        follow(AppBackupRun(folder, request.packageName, startedAt), baseline)
        return null
    }

    /**
     * Picks up a backup that runs now in [folder] (started before ThorSM was opened again): its progress file names an
     * app, isn't finished and changed lately. Nothing when a backup is followed already.
     */
    suspend fun resume(folder: String) {
        if (_run.value?.running == true) return
        val progress = readProgress(folder) ?: return
        val now = clock() / MS_PER_S
        if (progress.finished || now - progress.time > STALL_MS / MS_PER_S) return
        AppLog.i(TAG) { "a backup of ${progress.packageName} runs in $folder; following it" }
        follow(AppBackupRun(folder, progress.packageName, progress.time, progress, progress.takeIf { it.done > 0 }), folders.statusOf(folder))
    }

    /** Forgets a backup that ended, so its result no longer shows. */
    fun dismiss() {
        _run.update { if (it?.running == false) null else it }
    }

    private fun follow(start: AppBackupRun, baseline: StatusFile?) {
        _run.value = start
        watch?.cancel()
        watch = scope.launch { watchProgress(start, baseline) }
    }

    /**
     * Reads the progress file every [POLL_MS] until it says done or failed. A status line SaveScript wrote without
     * progress (the request was refused) ends it too, and so does [STALL_MS] with nothing new.
     */
    private suspend fun watchProgress(start: AppBackupRun, baseline: StatusFile?) {
        var lastChange = clock()
        var last: AppBackupProgress? = start.progress
        while (true) {
            delay(POLL_MS)
            val progress = readProgress(start.folder)?.takeIf { it.packageName == start.packageName && it.time >= start.startedAt - CLOCK_SLACK_S }
            if (progress != null && progress != last) {
                last = progress
                lastChange = clock()
                _run.update { run -> run?.copy(progress = progress, first = run.first ?: progress.takeIf { it.done > 0 }) }
            }
            val status = folders.statusOf(start.folder)?.takeIf { it.time != null && it.time != baseline?.time && it.state.startsWith(STATUS_PREFIX) }
            val result = resultOf(progress, status) ?: if (clock() - lastChange > STALL_MS) {
                AppBackupResult.Failed(UiText.Res(R.string.app_backups_no_answer))
            } else {
                null
            }
            if (result != null) {
                AppLog.i(TAG) { "backup of ${start.packageName} ended: $result" }
                // The snapshots list has the new backup before the screens hear it's done, so they read it there.
                if (result is AppBackupResult.Done) snapshots.refresh(start.folder, quiet = true)
                _run.update { it?.copy(result = result) }
                return
            }
        }
    }

    private suspend fun readProgress(folder: String): AppBackupProgress? =
        folders.readFile(folder, spec.progressFile)?.let(AppProgressParser::parse)

    companion object {
        private const val TAG = "AppBackupsRepository"
        private const val MAX_LOGGED_LINES = 10
        private const val MS_PER_S = 1_000L
        private const val POLL_MS = 1_500L

        /**
         * With nothing new for this long the backup counts as stopped. Long: measuring a big app's data before the
         * first byte is read writes nothing for minutes.
         */
        private const val STALL_MS = 20 * 60_000L

        /** The seconds ThorSM's start and SaveScript's `date +%s` may differ by. */
        private const val CLOCK_SLACK_S = 5L
        private const val STATUS_PREFIX = "appbackup"

        /** `appbackup: <package> backed up (<id>, <bytes> bytes)`. */
        private val BACKED_UP = Regex("""backed up \(([^,]+), (\d{1,18}) bytes\)""")

        /** How a backup ended from its last [progress] and a fresh `appbackup` [status] line; null while it runs. */
        fun resultOf(progress: AppBackupProgress?, status: StatusFile?): AppBackupResult? {
            val state = status?.state
            return when {
                progress?.phase == AppBackupPhase.DONE -> {
                    val bytes = state?.let { BACKED_UP.find(it) }?.groupValues?.get(2)?.toLongOrNull()
                    AppBackupResult.Done(progress.id, bytes)
                }
                progress?.phase == AppBackupPhase.FAILED ->
                    AppBackupResult.Failed(UiText.Raw(progress.message ?: state ?: progress.phase.word))
                state == null -> null
                StatusOutcome.isFailure(state) -> AppBackupResult.Failed(UiText.Raw(state))
                // A status line without the progress saying so: the run ended, so trust the line.
                BACKED_UP.containsMatchIn(state) -> AppBackupResult.Done(
                    BACKED_UP.find(state)?.groupValues?.get(1),
                    BACKED_UP.find(state)?.groupValues?.get(2)?.toLongOrNull(),
                )
                else -> null
            }
        }
    }
}

/** Free bytes on the storage that holds [dir], or null when the system won't say. */
private fun statFsFree(dir: File): Long? = runCatching { StatFs(dir.path).availableBytes }.getOrNull()
