package jr.brian.thorsm.data

import androidx.annotation.StringRes
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.history.CommandTimingStore
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.FolderLock
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.GateResult
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.domain.ActiveResolver
import jr.brian.thorsm.domain.ActiveSource
import jr.brian.thorsm.domain.ActiveState
import jr.brian.thorsm.domain.CommandEstimate
import jr.brian.thorsm.domain.InstalledVersion
import jr.brian.thorsm.domain.RunRecord
import jr.brian.thorsm.domain.SkipMenu
import jr.brian.thorsm.domain.StartAgain
import jr.brian.thorsm.domain.StartModes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/** Everything both screens show about the script. One instance, so the top and bottom screens stay in sync. */
data class ScriptSnapshot(
    val loaded: Boolean = false,
    val storageGranted: Boolean = false,
    /** null until checked. */
    val rootAvailable: Boolean? = null,
    val versions: List<InstalledVersion> = emptyList(),
    val active: ActiveState = EMPTY_ACTIVE,
    val busy: Busy? = null,
    val lastOutcome: CommandOutcome? = null,
    val manualRun: ManualRun? = null,
    val windowRun: WindowRun? = null,
    /**
     * A long run (a snapshot, restore, copy, export, import or app backup) goes on in the background, followed through
     * its progress file: the commands that take SaveScript's lock wait, the others don't.
     */
    val longRun: Boolean = false,
    /** The script these versions belong to; its commands are the buttons screens show. */
    val profile: ScriptProfile = AynRamScriptProfile,
) {
    /** The version the control panel acts on: the active one, else the one that ran last, else the newest. */
    val targetFolder: String?
        get() = active.activeFolder ?: active.lastRanFolder ?: versions.firstOrNull()?.folderName

    fun version(folder: String?): InstalledVersion? = versions.firstOrNull { it.folderName == folder }

    /** [command] can start now: nothing runs, and it isn't a long one while another long run goes on ([longRun]). */
    fun canRun(command: ScriptCommandSpec): Boolean = busy == null && !(longRun && command.id in profile.progress?.commandIds.orEmpty())

    /** Starting [folder] would stop another version that is running now. */
    fun startReplaces(folder: String): Boolean = active.running == true && active.activeFolder != folder

    companion object {
        val EMPTY_ACTIVE = ActiveState(null, ActiveSource.NONE, null, null, null, null, null, null, null, null)
    }
}

/** [command] runs for [folder]; [estimate] is about how long it takes, from its last runs (none before the first). */
data class Busy(val folder: String, val command: ScriptCommandSpec, val estimate: CommandEstimate? = null)

sealed interface CommandOutcome {
    val folder: String
    val command: ScriptCommandSpec

    /** What the script itself wrote about the run (its status line), or null when the message is ThorSM's own. */
    val scriptText: String?
        get() = when (this) {
            is Done -> status?.state
            is Warning -> status.state
            is Failed -> (message as? UiText.Raw)?.text
        }

    /**
     * The command ran; [status] is the line it wrote to dropcache_status.txt. [notice] is ThorSM's own news about the
     * version, shown with it once (an update the script made from its own menu, accepted just before).
     */
    data class Done(
        override val folder: String,
        override val command: ScriptCommandSpec,
        val status: StatusFile?,
        val notice: UiText? = null,
    ) : CommandOutcome

    /** The command ran but didn't do it all, for a reason the user can act on: [warning] says what to do. */
    data class Warning(
        override val folder: String,
        override val command: ScriptCommandSpec,
        val status: StatusFile,
        val warning: StatusWarning,
    ) : CommandOutcome

    data class Failed(override val folder: String, override val command: ScriptCommandSpec, val message: UiText) : CommandOutcome

    /** This result with [notice] shown with it when it is [Done]; as it is otherwise. */
    fun withNotice(notice: UiText?): CommandOutcome = if (notice != null && this is Done) copy(notice = notice) else this

    /** It says another snapshot, restore or backup held SaveScript's lock, so this one did nothing. */
    val busy: Boolean
        get() = (this is Warning && warning == StatusWarning.BUSY) || (this is Failed && message == StatusWarning.BUSY.advice)
}

/** A status line that is neither a success nor a failure, with [advice] on what the user can do about it. */
enum class StatusWarning(val advice: UiText) {
    /** Another snapshot or restore held SaveScript's lock, so the command did nothing. */
    BUSY(UiText.Res(R.string.outcome_warning_busy)),

    /** A backup skipped emulators whose files kept changing while it copied them. */
    STILL_CHANGING(UiText.Res(R.string.outcome_warning_still_changing)),

    /** SaveScript has no emulators to back up. */
    NO_EMULATORS(
        UiText.Res(R.string.outcome_warning_no_emulators, listOf(UiText.Res(R.string.section_tools), UiText.Res(R.string.tools_emulators_title))),
    ),
}

/** No PServerBinder: the user runs [launcherPath] from Run script as Root while the app watches the status file. */
data class ManualRun(
    val folder: String,
    val command: ScriptCommandSpec,
    val launcherPath: String,
    val baseline: StatusFile?,
)

/** A root start (8.5 and later) waiting while AynRamScript's own window is open; it ends when the status file changes. */
data class WindowRun(
    val folder: String,
    val command: ScriptCommandSpec,
    val baseline: StatusFile?,
    /** The version calls its window "the menu" (8.8 and later: it can skip it), so the screens do too. */
    val menu: Boolean = false,
)

/**
 * A result that no longer matches whether the script runs: a start that came up while the script has stopped since (from
 * AynRamScript's menu or notification, say), or a stop while it runs again. Results that say nothing about whether it
 * runs, like a report, a failure or a list, are never stale.
 */
object StaleOutcome {
    /** AynRamScript 8.7 and 8.8 after their window or menu closed with nothing changed. */
    private val STILL_RUNNING = Regex("""\bStill running \(pid \d+\)""")

    /** True when the script runs ([running]) the opposite way from what [outcome] says. False while [running] is unknown. */
    fun isStale(outcome: CommandOutcome, running: Boolean?): Boolean {
        val claims = claimsRunning(outcome) ?: return false
        return running != null && running != claims
    }

    /** Whether [outcome] says the script runs (true) or is stopped (false); null when it says neither. */
    fun claimsRunning(outcome: CommandOutcome): Boolean? {
        val status = when (outcome) {
            is CommandOutcome.Done -> outcome.status
            is CommandOutcome.Warning -> outcome.status
            is CommandOutcome.Failed -> return null
        }
        return when (outcome.command.kind) {
            CommandKind.START -> status?.takeIf { it.isRunningState || STILL_RUNNING.containsMatchIn(it.state) }?.let { true }
            CommandKind.STOP -> false
            else -> null
        }
    }
}

/** How a command's line in dropcache_status.txt becomes its result. */
object StatusOutcome {
    /**
     * A failure message: "start failed: why", "now failed: why", "savescript_ctl.sh refused: why", or SaveScript's
     * "autostart on failed, see the log". Never a count ("0 failed," if a summary ever lists it before other counts).
     */
    private val FAILURE_MESSAGE = Regex("""(?<![0-9] )\b(failed|refused)[:,]""")

    /** A failed count above zero, like the end of SaveScript's "now: 1 backed up, ..., 2 failed". */
    private val NONZERO_FAILED_COUNT = Regex("""\b0*[1-9][0-9]* failed\b""")

    /** SaveScript's "now: another snapshot is in progress" and "start: a snapshot or restore is in progress, try again". */
    private val IN_PROGRESS = Regex("""\bis in progress\b""")

    /** An unstable count above zero, like SaveScript's "now: 1 backed up, ..., 1 unstable, 0 failed". */
    private val NONZERO_UNSTABLE_COUNT = Regex("""\b0*[1-9][0-9]* unstable\b""")

    /** SaveScript's "now: no emulators configured". */
    private val NO_EMULATORS = Regex("""\bno emulators configured\b""")

    /** The result once [now] is newer than [baseline], or null while the script hasn't written yet. */
    fun after(folder: String, command: ScriptCommandSpec, baseline: StatusFile?, now: StatusFile?): CommandOutcome? {
        if (now?.time == null || now.time == baseline?.time) return null
        return of(folder, command, now)
    }

    /** [status] as the result of [command]: failed when the script says so, a warning when it says what to do instead. */
    fun of(folder: String, command: ScriptCommandSpec, status: StatusFile?): CommandOutcome {
        if (status == null) return CommandOutcome.Done(folder, command, null)
        if (isFailure(status.state)) return CommandOutcome.Failed(folder, command, UiText.Raw(status.state))
        val warning = warningOf(status.state) ?: return CommandOutcome.Done(folder, command, status)
        return CommandOutcome.Warning(folder, command, status, warning)
    }

    /** True when the status line [state] reports a failure. A summary's "0 failed" is a success. */
    fun isFailure(state: String): Boolean =
        FAILURE_MESSAGE.containsMatchIn(state) || NONZERO_FAILED_COUNT.containsMatchIn(state)

    /** The warning in the status line [state], or null when it has none. A failure ([isFailure]) wins over a warning. */
    fun warningOf(state: String): StatusWarning? = when {
        IN_PROGRESS.containsMatchIn(state) -> StatusWarning.BUSY
        NONZERO_UNSTABLE_COUNT.containsMatchIn(state) -> StatusWarning.STILL_CHANGING
        NO_EMULATORS.containsMatchIn(state) -> StatusWarning.NO_EMULATORS
        else -> null
    }
}

data class LogText(val text: String, val fromRoot: Boolean)

data class ReportText(val folder: String, val text: String, val timeMillis: Long)

/**
 * One script profile's versions, state and commands. One instance per profile ([ScriptRepositories]), shared by both
 * screens so they stay in sync.
 */
class ScriptRepository(
    private val root: RootCommands,
    private val folders: VersionFolders,
    private val history: RunHistoryStore,
    /** Checks a version's files before each command runs them. */
    private val gate: ScriptFileGate,
    private val scope: CoroutineScope,
    /** How long commands took, for [Busy.estimate]; none kept when null. */
    private val timings: CommandTimingStore? = null,
    /** The script's lock on a version folder; null when the script has none. */
    private val folderLock: FolderLock? = null,
    /** "Start without the menu" from Settings, read at each start. */
    private val startWithoutMenu: suspend () -> Boolean = { false },
) {
    private val resolver = ActiveResolver()
    private val probeCommand = RuntimeProbe.command(folders.profile.runtime)
    private val runningCommand = RuntimeProbe.runningCommand(folders.profile.runtime)
    private val commandLock = Mutex()
    private val refreshLock = Mutex()

    /** Quiet commands running or waiting for [commandLock] ([runQuietly]). */
    private val quietRuns = AtomicInteger(0)
    private var watchJob: Job? = null

    /** The script this repository runs. */
    val profile: ScriptProfile get() = folders.profile

    private val _state = MutableStateFlow(ScriptSnapshot(profile = folders.profile))
    val state: StateFlow<ScriptSnapshot> = _state.asStateFlow()

    private val _report = MutableStateFlow<ReportText?>(null)
    val report: StateFlow<ReportText?> = _report.asStateFlow()

    /** The version folder the script has locked, by name, as of the last [refresh]; see [FolderLock.lockedFolder]. */
    val lockedFolder: StateFlow<String?> = folderLock?.lockedFolder ?: MutableStateFlow<String?>(null).asStateFlow()

    init {
        scope.launch {
            _state.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { watched ->
                while (watched) {
                    refresh()
                    delay(STATE_POLL_MS)
                }
            }
        }
    }

    suspend fun refresh() = refreshLock.withLock {
        // Only the result shown before the probe can be judged by it; one that came in meanwhile is newer than the probe.
        val shownBefore = _state.value.lastOutcome
        val granted = folders.hasAccess()
        val rootOk = root.isAvailable()
        val versions = if (granted) folders.scan() else emptyList()
        val probe = if (rootOk) {
            root.exec(probeCommand).getOrNull()?.let { RuntimeProbe.parse(it, profile.runtime.fingerprintFiles.size) }
        } else {
            null
        }
        if (rootOk) folderLock?.refresh()
        val records = history.records.first()
        val active = resolver.resolve(versions, probe, records)
        _state.update {
            val stale = it.lastOutcome != null && it.lastOutcome == shownBefore && StaleOutcome.isStale(it.lastOutcome, active.running)
            if (stale) AppLog.i(TAG) { "dropping the last result: the script ${if (active.running == true) "runs" else "stopped"} since" }
            it.copy(
                loaded = true,
                storageGranted = granted,
                rootAvailable = rootOk,
                versions = versions,
                active = active,
                lastOutcome = if (stale) null else it.lastOutcome,
            )
        }
    }

    /**
     * Whether the script runs, from one short root call that reads no folders and leaves [state] as it is: for a script
     * that isn't on screen, so its state isn't polled. Null when root can't tell.
     */
    suspend fun checkRunning(): Boolean? =
        root.exec(runningCommand).getOrNull()?.let { RuntimeProbe.parse(it, fingerprintCount = 0).running }

    /**
     * Starts the script again after it stopped unexpectedly: the same start as last time ([StartAgain]), on the version
     * that was running. Null, running nothing, when there is no version or start to run.
     */
    suspend fun startAgain(interactive: Boolean = true): CommandOutcome? {
        val snapshot = _state.value
        val folder = snapshot.active.activeFolder ?: snapshot.active.lastRanFolder ?: return null
        val command = StartAgain.command(profile, folder, history.records.first(), snapshot.version(folder)?.status?.mode) ?: return null
        AppLog.i(TAG) { "starting ${profile.id} again: ${command.id} for $folder" }
        return run(folder, command, interactive)
    }

    /**
     * Runs [command] for the version in [folder]. With root it runs right away and returns when the script has written
     * its status. Without root it sets [ScriptSnapshot.manualRun] and watches the status file for the user's run. A
     * start that opens AynRamScript's own window runs in the background and sets [ScriptSnapshot.windowRun] instead.
     *
     * First, in every case, [gate] checks that the folder's files are the ones ThorSM installed or the user trusted. A
     * version with no record asks the user when [interactive] (someone pressed a button); work in the background passes
     * false and the command fails instead.
     *
     * While a quiet command ([runQuietly]) has the root shell, this one waits its turn, shown as busy from the start so
     * the press isn't lost, and runs right after it.
     */
    suspend fun run(folder: String, command: ScriptCommandSpec, interactive: Boolean = true): CommandOutcome? {
        val waiting = if (quietRuns.get() > 0) Busy(folder, command, estimateOf(command)) else null
        waiting?.let { busy -> _state.update { it.copy(busy = busy, lastOutcome = null) } }
        try {
            return runInTurn(folder, command, interactive)
        } finally {
            // Waited, then didn't go through the root shell after all (files not trusted, no root by then), or was
            // cancelled: not busy.
            if (waiting != null) _state.update { if (it.busy == waiting) it.copy(busy = null) else it }
        }
    }

    /**
     * Runs [command] for the version in [folder] in the background, root only, with nothing on screen: no busy state, no
     * run history and no result to show (the games list made when the app starts). Commands the user starts meanwhile
     * wait their turn ([run]) instead of running beside it, since each command reports through the same status file.
     * [gate] checks the files first, as for [run], but nobody is there to ask: a version with no record, or whose files
     * changed, doesn't run. Null without root; a failure is logged and returned.
     */
    suspend fun runQuietly(folder: String, command: ScriptCommandSpec): CommandOutcome? {
        if (!root.isAvailable()) return null
        quietRuns.incrementAndGet()
        try {
            return commandLock.withLock {
                val gateResult = gate.check(folder, interactive = false)
                if (gateResult is GateResult.Closed) return notRun(folder, command, gateResult, banner = false)
                val lockArgs = lockArgs(folder, command)
                root.exec(CommandLines.shellLine(profile, command, folders.shellPath(folder), lockArgs)).fold(
                    onSuccess = {
                        if (lockArgs.isNotEmpty()) folderLock?.refresh()
                        StatusOutcome.of(folder, command, folders.statusOf(folder))
                    },
                    onFailure = { e ->
                        AppLog.w(TAG, e) { "${command.args} failed for $folder (in the background)" }
                        CommandOutcome.Failed(folder, command, UiText.Res(R.string.error_root_failed, listOf(e.message.orEmpty())))
                    },
                )
            }
        } finally {
            quietRuns.decrementAndGet()
        }
    }

    /**
     * Starts [command] for the version in [folder] in the background and returns as soon as the root shell has started
     * it, for a command that can run for minutes (an app backup); the caller follows its progress file. The file check
     * comes first, as for [run] (asking the user when [interactive]), and the start waits for a command that runs now.
     * Nothing is busy meanwhile: the script's own lock refuses a second snapshot or backup. Null when it started; else
     * why it didn't (no root: there's no launcher for it).
     */
    suspend fun runInBackground(folder: String, command: ScriptCommandSpec, interactive: Boolean = true): CommandOutcome.Failed? =
        commandLock.withLock {
            val gateResult = gate.check(folder, interactive)
            if (gateResult is GateResult.Closed) return notRun(folder, command, gateResult, banner = false)
            if (!root.isAvailable()) return CommandOutcome.Failed(folder, command, UiText.Res(R.string.error_root_needed))
            root.exec(CommandLines.detachedShellLine(profile, command, folders.shellPath(folder), lockArgs(folder, command))).fold(
                onSuccess = {
                    AppLog.i(TAG) { "${command.args} for $folder runs in the background" }
                    history.add(RunRecord(folder, command, System.currentTimeMillis(), viaRoot = true))
                    null
                },
                onFailure = { e ->
                    AppLog.w(TAG, e) { "${command.args} failed for $folder" }
                    CommandOutcome.Failed(folder, command, UiText.Res(R.string.error_root_failed, listOf(e.message.orEmpty())))
                },
            )
        }

    private suspend fun runInTurn(folder: String, asked: ScriptCommandSpec, interactive: Boolean): CommandOutcome? = commandLock.withLock {
        val command = startWithLaunchers(folder, asked)
        val gateResult = gate.check(folder, interactive)
        if (gateResult is GateResult.Closed) return notRun(folder, command, gateResult)
        val notice = (gateResult as? GateResult.Updated)?.notice
        if (notice != null) AppLog.i(TAG) { "$folder was updated from the script's own menu; its files match the release" }
        if (!root.isAvailable()) {
            startManualRun(folder, command, notice)
            return null
        }
        val windowFile = profile.windowFile
        val hasWindow = windowFile != null && folders.firstExisting(folder, listOf(windowFile)) != null
        val extraArgs = skipMenuArgs(folder, command, hasWindow)
        val skipsWindow = extraArgs.isNotEmpty() || skipsWindowInSettings(folder, command, hasWindow)
        if (command.opensWindow(hasWindow, skipsWindow)) {
            startWindowRun(folder, command, notice)
            return null
        }
        _state.update { it.copy(busy = Busy(folder, command, estimateOf(command)), lastOutcome = null) }
        val shell = folders.shellPath(folder)
        val startedNs = System.nanoTime()
        val outcome = root.exec(CommandLines.shellLine(profile, command, shell, extraArgs + lockArgs(folder, command))).fold(
            onSuccess = {
                history.add(RunRecord(folder, command, System.currentTimeMillis(), viaRoot = true))
                val status = folders.statusOf(folder)
                if (command.kind == CommandKind.REPORT) loadReport(folder)
                StatusOutcome.of(folder, command, status).withNotice(notice)
            },
            onFailure = { e ->
                AppLog.w(TAG, e) { "${command.args} failed for $folder" }
                CommandOutcome.Failed(folder, command, UiText.Res(R.string.error_root_failed, listOf(e.message.orEmpty())))
            },
        )
        if (outcome is CommandOutcome.Done) recordTime(command, (System.nanoTime() - startedNs) / NANOS_PER_MS)
        _state.update { it.copy(busy = null, lastOutcome = outcome) }
        refresh()
        outcome
    }

    /** About how long [command] takes, from its last runs; null before the first, or when they can't be read. */
    private suspend fun estimateOf(command: ScriptCommandSpec): CommandEstimate? {
        val store = timings ?: return null
        return try {
            CommandEstimate.of(store.estimateMs(command.id))
        } catch (e: IOException) {
            AppLog.w(TAG, e) { "cannot read how long ${command.id} took before" }
            null
        }
    }

    /** Keeps how long a finished [command] took. Only runs that went through: a failure or a warning ends early. */
    private suspend fun recordTime(command: ScriptCommandSpec, durationMs: Long) {
        val store = timings ?: return
        try {
            store.record(command.id, durationMs)
        } catch (e: IOException) {
            AppLog.w(TAG, e) { "cannot keep how long ${command.id} took" }
        }
    }

    /**
     * The window-skip argument for a start in [folder] when "Start without the menu" is on and the version takes it
     * ([SkipMenu.extraArgs]); none otherwise, so an older version starts as it always has.
     */
    private suspend fun skipMenuArgs(folder: String, command: ScriptCommandSpec, hasWindow: Boolean): List<String> {
        val skip = profile.windowSkip
        if (skip == null || !hasWindow || !command.isStart || !startWithoutMenu()) return emptyList()
        val args = SkipMenu.extraArgs(skip, command, on = true, supports = folders.takesWindowSkip(folder))
        if (args.isEmpty()) AppLog.i(TAG) { "$folder doesn't take ${skip.arg}; its start opens the menu" }
        return args
    }

    /** `lock` for a start whose version knows it ([FolderLock.startArgs]); the next [refresh] reads the lock. */
    private suspend fun lockArgs(folder: String, command: ScriptCommandSpec): List<String> =
        folderLock?.startArgs(folder, command).orEmpty()

    /**
     * A start in [folder] whose settings file turns the window off (`WINDOW=off`) doesn't wait for the window. Only a
     * version that knows the setting (it takes the skip argument too) honors it; an older one opens the window anyway.
     */
    private suspend fun skipsWindowInSettings(folder: String, command: ScriptCommandSpec, hasWindow: Boolean): Boolean =
        hasWindow && command.isStart && folders.windowOffInSettings(folder) && folders.takesWindowSkip(folder)

    /**
     * [command] didn't run because of [closed]; the screens show why when [banner]: unless the user chose it just now,
     * or it ran quietly ([runQuietly]).
     */
    private fun notRun(
        folder: String,
        command: ScriptCommandSpec,
        closed: GateResult.Closed,
        banner: Boolean = closed.banner,
    ): CommandOutcome.Failed {
        AppLog.w(TAG) { "${command.args} not run for $folder: ${closed.why}" }
        val failed = CommandOutcome.Failed(folder, command, closed.message)
        if (banner) _state.update { it.copy(lastOutcome = failed) }
        return failed
    }

    private suspend fun startManualRun(folder: String, command: ScriptCommandSpec, notice: UiText?) {
        val launcher = folders.firstExisting(folder, command.launchers)
        if (launcher == null) {
            AppLog.w(TAG) { "$folder has none of ${command.launchers}" }
            val failed = CommandOutcome.Failed(folder, command, noLauncherMessage(folder))
            _state.update { it.copy(manualRun = null, lastOutcome = failed) }
            return
        }
        val baseline = folders.statusOf(folder)
        val run = ManualRun(folder, command, "${folders.shellPath(folder)}/$launcher", baseline)
        _state.update { it.copy(manualRun = run, lastOutcome = null) }
        watchJob?.cancel()
        watchJob = scope.launch { watchStatus(folder, command, baseline, viaRoot = false, R.string.error_manual_timeout, notice) }
    }

    /**
     * [command], or for a start whose mode [folder]'s version doesn't ship (no launcher of its own), the profile's
     * other start that it does ship (see [StartModes.withLaunchers]).
     */
    private suspend fun startWithLaunchers(folder: String, command: ScriptCommandSpec): ScriptCommandSpec {
        val starts = profile.commandsOf(CommandKind.START)
        if (!command.isStart || starts.size < 2) return command
        val present = starts.filter { folders.firstExisting(folder, it.launchers) != null }
        val chosen = StartModes.withLaunchers(command, present)
        if (chosen != command) AppLog.i(TAG) { "$folder has no ${command.mode} start; starting in ${chosen.mode} instead" }
        return chosen
    }

    /**
     * Why [folder] has no file for a command in Run script as Root. When the folder ships the script's own window, its
     * start launcher sets the rest there, so the message names it.
     */
    private suspend fun noLauncherMessage(folder: String): UiText {
        val windowFile = profile.windowFile
        val hasWindow = windowFile != null && folders.firstExisting(folder, listOf(windowFile)) != null
        val startLauncher = profile.firstCommand(CommandKind.START)?.launchers?.let { folders.firstExisting(folder, it) }
        return if (hasWindow && startLauncher != null) {
            UiText.Res(R.string.error_no_launcher_window, listOf(startLauncher))
        } else {
            UiText.Res(R.string.error_no_launcher)
        }
    }

    /**
     * Starts in the background, so the root shell doesn't wait the up to 200 seconds AynRamScript's window stays open,
     * and watches the status file for the user's answer in that window.
     */
    private suspend fun startWindowRun(folder: String, command: ScriptCommandSpec, notice: UiText?) {
        val baseline = folders.statusOf(folder)
        root.exec(CommandLines.detachedShellLine(profile, command, folders.shellPath(folder), lockArgs(folder, command))).onFailure { e ->
            AppLog.w(TAG, e) { "${command.args} failed for $folder" }
            val failed = CommandOutcome.Failed(folder, command, UiText.Res(R.string.error_root_failed, listOf(e.message.orEmpty())))
            _state.update { it.copy(windowRun = null, lastOutcome = failed) }
            return
        }
        AppLog.i(TAG) { "${command.args} for $folder runs in the background while its window is open" }
        val run = WindowRun(folder, command, baseline, menu = folders.takesWindowSkip(folder))
        _state.update { it.copy(windowRun = run, lastOutcome = null) }
        watchJob?.cancel()
        watchJob = scope.launch { watchStatus(folder, command, baseline, viaRoot = true, R.string.error_window_timeout, notice) }
    }

    /** Waits for the status file to change after [baseline], then records the run like one that returned right away. */
    private suspend fun watchStatus(
        folder: String,
        command: ScriptCommandSpec,
        baseline: StatusFile?,
        viaRoot: Boolean,
        @StringRes timeoutMessage: Int,
        notice: UiText?,
    ) {
        val deadline = System.currentTimeMillis() + MANUAL_WATCH_MS
        while (System.currentTimeMillis() < deadline) {
            delay(MANUAL_POLL_MS)
            val outcome = StatusOutcome.after(folder, command, baseline, folders.statusOf(folder))?.withNotice(notice) ?: continue
            history.add(RunRecord(folder, command, System.currentTimeMillis(), viaRoot = viaRoot))
            if (command.kind == CommandKind.REPORT) loadReport(folder)
            _state.update { it.copy(manualRun = null, windowRun = null, lastOutcome = outcome) }
            refresh()
            return
        }
        _state.update {
            it.copy(
                manualRun = null,
                windowRun = null,
                lastOutcome = CommandOutcome.Failed(folder, command, UiText.Res(timeoutMessage, listOf(profile.status.file))),
            )
        }
    }

    /** Stops waiting for a manual run or AynRamScript's window. The script itself carries on. */
    fun stopWatching() {
        watchJob?.cancel()
        _state.update { it.copy(manualRun = null, windowRun = null) }
    }

    fun clearOutcome() {
        _state.update { it.copy(lastOutcome = null) }
    }

    /** Shows [outcome] on every screen, for a command that ran in the background ([runInBackground]). */
    fun showOutcome(outcome: CommandOutcome) {
        _state.update { it.copy(lastOutcome = outcome) }
    }

    /** A long run started ([running]) or ended in the background. */
    fun setLongRun(running: Boolean) {
        _state.update { it.copy(longRun = running) }
    }

    /** Marks a long run as started, at once, unless one already is ([ScriptSnapshot.longRun]); false when one was. */
    fun claimLongRun(): Boolean {
        while (true) {
            val now = _state.value
            if (now.longRun) return false
            if (_state.compareAndSet(now, now.copy(longRun = true))) return true
        }
    }

    /** Clears a busy result about [folder] ([CommandOutcome.busy]): the run that held the lock has ended. */
    fun clearBusyOutcome(folder: String) {
        _state.update { s -> if (s.lastOutcome?.let { it.busy && it.folder == folder } == true) s.copy(lastOutcome = null) else s }
    }

    /** The running copy's log through root, else the last 25 lines in the active (or last run) folder's status file. */
    suspend fun readLog(): Result<LogText> {
        val logFile = profile.runtime.logFile
        if (logFile != null && root.isAvailable()) {
            root.readFile(profile.runtime.path(logFile)).getOrNull()?.takeIf { it.isNotBlank() }?.let {
                return Result.success(LogText(it, fromRoot = true))
            }
        }
        val folder = _state.value.targetFolder ?: return Result.failure(NoSuchElementException("no version installed"))
        val tail = folders.statusOf(folder)?.logTail
        return if (tail.isNullOrBlank()) {
            Result.failure(NoSuchElementException("no log in $folder"))
        } else {
            Result.success(LogText(tail, fromRoot = false))
        }
    }

    suspend fun loadReport(folder: String): ReportText? {
        val text = profile.reportFile?.let { folders.readFile(folder, it) } ?: return null
        return ReportText(folder, text, System.currentTimeMillis()).also { _report.value = it }
    }

    /**
     * Runs [block], which changes version [folder] (a delete), once the script's lock on it or the install root is
     * lifted ([FolderLock.withUnlocked]). Fails with `FolderLockedException`, not running [block], when it stays locked.
     */
    suspend fun <T> withUnlocked(folder: String, block: suspend () -> Result<T>): Result<T> =
        folderLock?.withUnlocked(folder, block) ?: block()

    /** Grants all-files access through root (`appops`), so the user doesn't have to find the setting. */
    suspend fun grantStorageWithRoot(packageName: String): Boolean {
        if (!root.isAvailable()) return false
        // Both modes, like the Settings toggle: file access reads the uid mode, MediaProvider renames read the package mode.
        root.exec(
            "appops set $packageName MANAGE_EXTERNAL_STORAGE allow; appops set --uid $packageName MANAGE_EXTERNAL_STORAGE allow",
        )
        refresh()
        return folders.hasAccess()
    }

    private companion object {
        const val TAG = "ScriptRepository"
        const val STATE_POLL_MS = 5_000L
        const val MANUAL_POLL_MS = 2_000L
        const val MANUAL_WATCH_MS = 10 * 60_000L
        const val NANOS_PER_MS = 1_000_000L
    }
}
