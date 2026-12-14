package jr.brian.thorsm.data.progress

import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.StatusOutcome
import jr.brian.thorsm.data.StatusWarning
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.ProgressSpec
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.StatusFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One profile's long runs ([ProgressSpec]): starts a snapshot, restore, copy, export, import or app backup in the
 * background and follows its progress file until it ends, one at a time. One per profile that writes progress, kept for
 * the app's life, so a run carries on (and shows on the bottom screen) while the screens change. It polls only while a
 * run is followed.
 */
class RunProgressRepository(
    private val folders: VersionFolders,
    private val scripts: ScriptRepository,
    private val root: RootCommands,
    private val scope: CoroutineScope,
    /** Milliseconds since 1970; a test passes its own. */
    private val clock: () -> Long = System::currentTimeMillis,
    private val pollMs: Long = POLL_MS,
    /** While nothing changes, the run's process is checked this often. */
    private val pidCheckMs: Long = PID_CHECK_MS,
) {
    val spec: ProgressSpec = requireNotNull(folders.profile.progress) { "${folders.profile.id} writes no progress" }

    private val _run = MutableStateFlow<ProgressRun?>(null)

    /** The run started last, while it runs and after it ended until [dismiss]; null before the first. */
    val run: StateFlow<ProgressRun?> = _run.asStateFlow()
    private var watch: Job? = null
    private val beforeEnd = mutableMapOf<RunCommand, suspend (ProgressRun) -> Unit>()

    /** A long run is starting or followed now ([claim]). */
    val busy: Boolean get() = scripts.state.value.longRun

    /**
     * Takes the one long run there can be, at once and before anything async, so a second start while one starts or
     * is followed is ignored; the long commands' buttons go off ([ScriptRepository]'s long run). False
     * when it's taken. Pass `claimed` to [start] or [runCommand], which free it when nothing starts, or [release] it.
     */
    fun claim(): Boolean = scripts.claimLongRun()

    /** Frees a [claim] when nothing was started with it. */
    fun release() = scripts.setLongRun(false)

    /** Runs [block] while a [claim] is held, freeing it when [block] throws (the screen that asked is gone). */
    inline fun <T> whileClaimed(block: () -> T): T =
        try {
            block()
        } catch (e: Throwable) {
            release()
            throw e
        }

    /** [folder]'s version writes progress (older ones run their commands in the foreground). */
    suspend fun supported(folder: String): Boolean = folders.firstExisting(folder, listOf(spec.writer)) != null

    /** The long run [command] is, when it is one of [ProgressSpec.commandIds]; null otherwise. */
    fun commandOf(command: ScriptCommandSpec): RunCommand? =
        if (command.id in spec.commandIds) RunCommand.of(command.args.substringBefore(ARG_SEPARATOR)) else null

    /** [action] runs when a [command] run has ended, before the screens hear it (an app backup reads the list again). */
    fun beforeEnd(command: RunCommand, action: suspend (ProgressRun) -> Unit) {
        beforeEnd[command] = action
    }

    /**
     * Starts [command] for [folder] in the background on [subject] and follows it in [run]. Null when it started;
     * else why not: another run starts or is followed, or the root shell didn't start it. [claimed]: the caller holds
     * the [claim], freed here when nothing starts.
     */
    suspend fun start(
        folder: String,
        command: ScriptCommandSpec,
        subject: String?,
        interactive: Boolean = true,
        claimed: Boolean = false,
    ): CommandOutcome.Failed? {
        val kind = commandOf(command)
        if (kind == null) {
            if (claimed) release()
            return CommandOutcome.Failed(folder, command, UiText.Res(R.string.progress_unknown_command))
        }
        if (!claimed && !claim()) return CommandOutcome.Failed(folder, command, StatusWarning.BUSY.advice)
        val baseline = whileClaimed { folders.statusOf(folder) }
        val startedAt = clock() / MS_PER_S
        whileClaimed { scripts.runInBackground(folder, command, interactive) }?.let { failed ->
            release()
            return failed
        }
        AppLog.i(TAG) { "following ${kind.word} ${subject ?: "-"} in $folder" }
        follow(ProgressRun(folder, kind, subject, startedAt), baseline)
        return null
    }

    /**
     * Runs [command] the way a button does and waits for its result, like [ScriptRepository.run]: in a version that
     * writes progress, in the background while [run] follows it, and its result goes on every screen when it ends;
     * in an older one, in the foreground through [ScriptRepository.run]. The wait goes on in the app's scope, so the
     * result is shown even when the screen that asked is gone.
     *
     * One long run at a time: without [claimed] (the caller holds the [claim]) it takes it first, and while another
     * run starts or is followed nothing runs and the busy result comes back, with no banner.
     */
    suspend fun runCommand(folder: String, command: ScriptCommandSpec, subject: String?, claimed: Boolean = false): CommandOutcome? {
        val kind = commandOf(command)
        if (kind == null) {
            if (claimed) release()
            return scripts.run(folder, command)
        }
        if (!claimed && !claim()) return CommandOutcome.Failed(folder, command, StatusWarning.BUSY.advice)
        if (!whileClaimed { supported(folder) }) {
            release()
            return scripts.run(folder, command)
        }
        return scope.async {
            val baseline = folders.statusOf(folder)
            val failed = start(folder, command, subject, claimed = true)
            if (failed != null) {
                scripts.showOutcome(failed)
                return@async failed
            }
            val mine = _run.value
            val ended = _run.first { it == null || it.end != null || !it.sameRunAs(mine) }?.takeIf { it.sameRunAs(mine) }
            val outcome = outcomeOf(folder, command, ended?.end, RunTracker.freshStatus(folders.statusOf(folder), baseline, kind))
            scripts.showOutcome(outcome)
            outcome
        }.await()
    }

    /**
     * Picks up a run that goes on now in [folder] (started before ThorSM was opened again): its progress file has no
     * last line and its process is alive. Nothing when a run is followed already, or for a version that writes none.
     */
    suspend fun resume(folder: String) {
        if (busy || !supported(folder)) return
        val progress = readProgress(folder) ?: return
        if (progress.finished || alive(progress.pid) != true || !claim()) return
        val baseline = whileClaimed { folders.statusOf(folder) }
        AppLog.i(TAG) { "${progress.command.word} ${progress.subject ?: "-"} runs in $folder; following it" }
        follow(ProgressRun(folder, progress.command, progress.subject, progress.time, resumed = true).withProgress(progress), baseline)
    }

    /** Forgets a run that ended, so its result no longer shows. */
    fun dismiss() {
        _run.update { if (it?.running == false) null else it }
    }

    private fun ProgressRun.sameRunAs(other: ProgressRun?): Boolean =
        other != null && folder == other.folder && command == other.command && startedAt == other.startedAt

    private fun follow(start: ProgressRun, baseline: StatusFile?) {
        _run.value = start
        watch?.cancel()
        watch = scope.launch { watchProgress(start, baseline) }
    }

    /**
     * Reads the progress file every [pollMs] until the run ends ([RunTracker.endOf]). While nothing changes, the
     * process is checked every [pidCheckMs]; [STALL_MS] with nothing new ends it as not answering. Refused because
     * another run held SaveScript's lock, it follows that run instead ([RunTracker.followInstead]), so the run that
     * really goes on keeps its card. Once a run ends, a busy result about it is cleared.
     */
    private suspend fun watchProgress(start: ProgressRun, startBaseline: StatusFile?) {
        var lastChange = clock()
        var lastPidCheck = clock()
        var current = start
        var baseline = startBaseline
        val folder = start.folder
        while (true) {
            delay(pollMs)
            val progress = readProgress(folder)?.takeIf { RunTracker.belongs(current, it) }
            if (progress != null && progress != current.progress) {
                current = current.withProgress(progress)
                lastChange = clock()
                _run.value = current
            }
            val now = clock()
            val checkPid = current.progress?.takeIf { !it.finished && now - maxOf(lastChange, lastPidCheck) >= pidCheckMs }
            val alive = checkPid?.let {
                lastPidCheck = now
                alive(it.pid)
            }
            val statusNow = folders.statusOf(folder)
            val status = RunTracker.freshStatus(statusNow, baseline, current.command)
            val end = RunTracker.endOf(current, status, alive, stalled = now - lastChange > STALL_MS) ?: continue
            val instead = RunTracker.followInstead(current, end, readProgress(folder))
            if (instead != null && instead.progress?.let { alive(it.pid) } != false) {
                AppLog.i(TAG) { "${current.command.word} in $folder was refused; following the ${instead.command.word} that runs" }
                current = instead
                baseline = statusNow
                lastChange = clock()
                _run.value = current
                continue
            }
            AppLog.i(TAG) { "${current.command.word} in $folder ended: $end" }
            val ended = current.copy(end = end, endedAtMs = clock())
            beforeEnd[current.command]?.invoke(ended)
            if (end !is RunEnd.Refused) scripts.clearBusyOutcome(folder)
            // Free before the screens hear it ended, so a start right after isn't ignored.
            release()
            _run.value = ended
            return
        }
    }

    private suspend fun readProgress(folder: String): RunProgress? = folders.readFile(folder, spec.file)?.let(RunProgressParser::parse)

    /** Whether process [pid] is alive, through root (another app's processes are hidden); null when root can't tell. */
    private suspend fun alive(pid: Int): Boolean? {
        val answer = root.exec("[ -d /proc/$pid ] && echo $ALIVE || echo $GONE").getOrNull()?.trim() ?: return null
        return when (answer) {
            ALIVE -> true
            GONE -> false
            else -> null
        }
    }

    companion object {
        private const val TAG = "RunProgress"
        private const val MS_PER_S = 1_000L
        private const val POLL_MS = 1_500L
        private const val PID_CHECK_MS = 10_000L
        private const val ARG_SEPARATOR = ' '
        private const val ALIVE = "alive"
        private const val GONE = "gone"

        /**
         * With nothing new for this long a run counts as stopped. Long: measuring a big app's data before the first
         * byte is read writes nothing for minutes.
         */
        private const val STALL_MS = 20 * 60_000L

        /**
         * [command]'s result once its run [end]ed, from its fresh [status] line when SaveScript wrote one (so a
         * warning or a refusal reads as it always has), else from how it ended.
         */
        fun outcomeOf(folder: String, command: ScriptCommandSpec, end: RunEnd?, status: StatusFile?): CommandOutcome {
            val failure = end?.failure ?: UiText.Res(R.string.progress_end_no_answer)
            return when {
                // Refused, and another run that held the lock is followed instead: its status line says so.
                end == null && status != null -> StatusOutcome.of(folder, command, status)
                end == null || end is RunEnd.Killed || end is RunEnd.Stopped || end is RunEnd.NoAnswer -> CommandOutcome.Failed(folder, command, failure)
                // The last progress line holds the status line too, for a status file read in the same second.
                end is RunEnd.Done -> StatusOutcome.of(folder, command, status ?: end.status?.let { StatusFile(null, it, null, "") })
                status != null -> StatusOutcome.of(folder, command, status)
                else -> CommandOutcome.Failed(folder, command, failure)
            }
        }
    }
}
