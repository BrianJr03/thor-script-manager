package jr.brian.thorsm.data

import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.data.meminfo.MemInfoReader
import jr.brian.thorsm.data.root.RootShell
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.ScriptCommand
import jr.brian.thorsm.data.script.ScriptFiles
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.di.AppScope
import jr.brian.thorsm.domain.ActiveResolver
import jr.brian.thorsm.domain.ActiveSource
import jr.brian.thorsm.domain.ActiveState
import jr.brian.thorsm.domain.InstalledVersion
import jr.brian.thorsm.domain.RunRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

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
) {
    /** The version the control panel acts on: the active one, else the one that ran last, else the newest. */
    val targetFolder: String?
        get() = active.activeFolder ?: active.lastRanFolder ?: versions.firstOrNull()?.folderName

    fun version(folder: String?): InstalledVersion? = versions.firstOrNull { it.folderName == folder }

    /** Starting [folder] would stop another version that is running now. */
    fun startReplaces(folder: String): Boolean = active.running == true && active.activeFolder != folder

    companion object {
        val EMPTY_ACTIVE = ActiveState(null, ActiveSource.NONE, null, null, null, null, null, null, null, null)
    }
}

data class Busy(val folder: String, val command: ScriptCommand)

sealed interface CommandOutcome {
    val folder: String
    val command: ScriptCommand

    /** The command ran; [status] is the line it wrote to dropcache_status.txt. */
    data class Done(override val folder: String, override val command: ScriptCommand, val status: StatusFile?) : CommandOutcome
    data class Failed(override val folder: String, override val command: ScriptCommand, val message: UiText) : CommandOutcome
}

/** No PServerBinder: the user runs [launcherPath] from Run script as Root while the app watches the status file. */
data class ManualRun(
    val folder: String,
    val command: ScriptCommand,
    val launcherPath: String,
    val baseline: StatusFile?,
)

data class LogText(val text: String, val fromRoot: Boolean)

data class ReportText(val folder: String, val text: String, val timeMillis: Long)

@Singleton
class ScriptRepository @Inject constructor(
    private val root: RootShell,
    private val folders: VersionFolders,
    private val history: RunHistoryStore,
    private val memInfoReader: MemInfoReader,
    private val settings: SettingsStore,
    @param:AppScope private val scope: CoroutineScope,
) {
    private val resolver = ActiveResolver()
    private val commandLock = Mutex()
    private val refreshLock = Mutex()
    private var watchJob: Job? = null

    private val _state = MutableStateFlow(ScriptSnapshot())
    val state: StateFlow<ScriptSnapshot> = _state.asStateFlow()

    private val _memory = MutableStateFlow<List<MemInfo>>(emptyList())

    /** Recent /proc/meminfo readings, oldest first, sampled while anything collects this flow. */
    val memory: StateFlow<List<MemInfo>> = _memory.asStateFlow()

    private val _report = MutableStateFlow<ReportText?>(null)
    val report: StateFlow<ReportText?> = _report.asStateFlow()

    init {
        scope.launch {
            _state.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { watched ->
                while (watched) {
                    refresh()
                    delay(STATE_POLL_MS)
                }
            }
        }
        scope.launch {
            combine(
                _memory.subscriptionCount.map { it > 0 }.distinctUntilChanged(),
                settings.settings.map { it.livePollSeconds }.distinctUntilChanged(),
            ) { watched, seconds -> watched to seconds }.collectLatest { (watched, seconds) ->
                while (watched) {
                    memInfoReader.read()?.let { reading -> _memory.update { (it + reading).takeLast(MEMORY_SAMPLES) } }
                    delay(seconds * MILLIS_PER_SECOND)
                }
            }
        }
    }

    suspend fun refresh() = refreshLock.withLock {
        val granted = folders.hasAccess()
        val rootOk = root.isAvailable()
        val versions = if (granted) folders.scan() else emptyList()
        val probe = if (rootOk) {
            root.exec(RuntimeProbe.COMMAND).getOrNull()?.let(RuntimeProbe::parse)
        } else {
            null
        }
        val records = history.records.first()
        val active = resolver.resolve(versions, probe, records)
        _state.update {
            it.copy(loaded = true, storageGranted = granted, rootAvailable = rootOk, versions = versions, active = active)
        }
    }

    /**
     * Runs [command] for the version in [folder]. With root it runs right away and returns when the script has written
     * its status. Without root it sets [ScriptSnapshot.manualRun] and watches the status file for the user's run.
     */
    suspend fun run(folder: String, command: ScriptCommand): CommandOutcome? = commandLock.withLock {
        if (!root.isAvailable()) {
            startManualRun(folder, command)
            return null
        }
        _state.update { it.copy(busy = Busy(folder, command), lastOutcome = null) }
        val shell = folders.shellPath(folder)
        val outcome = root.exec(command.shellLine(shell)).fold(
            onSuccess = {
                history.add(RunRecord(folder, command, System.currentTimeMillis(), viaRoot = true))
                val status = folders.statusOf(folder)
                if (command == ScriptCommand.REPORT) loadReport(folder)
                if (status != null && status.state.contains(FAILED_MARKER)) {
                    CommandOutcome.Failed(folder, command, UiText.Raw(status.state))
                } else {
                    CommandOutcome.Done(folder, command, status)
                }
            },
            onFailure = { e ->
                AppLog.w(TAG, e) { "${command.args} failed for $folder" }
                CommandOutcome.Failed(folder, command, UiText.Res(R.string.error_root_failed, listOf(e.message.orEmpty())))
            },
        )
        _state.update { it.copy(busy = null, lastOutcome = outcome) }
        refresh()
        outcome
    }

    private suspend fun startManualRun(folder: String, command: ScriptCommand) {
        val launcher = folders.firstExisting(folder, command.launchers)
        if (launcher == null) {
            AppLog.w(TAG) { "$folder has none of ${command.launchers}" }
            val failed = CommandOutcome.Failed(folder, command, UiText.Res(R.string.error_no_launcher))
            _state.update { it.copy(manualRun = null, lastOutcome = failed) }
            return
        }
        val baseline = folders.statusOf(folder)
        val run = ManualRun(folder, command, "${folders.shellPath(folder)}/$launcher", baseline)
        _state.update { it.copy(manualRun = run, lastOutcome = null) }
        watchJob?.cancel()
        watchJob = scope.launch { watchStatus(run) }
    }

    /** Waits for the status file to change after the user runs the launcher, then records it like a root run. */
    private suspend fun watchStatus(run: ManualRun) {
        val deadline = System.currentTimeMillis() + MANUAL_WATCH_MS
        while (System.currentTimeMillis() < deadline) {
            delay(MANUAL_POLL_MS)
            val now = folders.statusOf(run.folder) ?: continue
            if (now.time == null || now.time == run.baseline?.time) continue
            history.add(RunRecord(run.folder, run.command, System.currentTimeMillis(), viaRoot = false))
            if (run.command == ScriptCommand.REPORT) loadReport(run.folder)
            val outcome = if (now.state.contains(FAILED_MARKER)) {
                CommandOutcome.Failed(run.folder, run.command, UiText.Raw(now.state))
            } else {
                CommandOutcome.Done(run.folder, run.command, now)
            }
            _state.update { it.copy(manualRun = null, lastOutcome = outcome) }
            refresh()
            return
        }
        _state.update {
            it.copy(
                manualRun = null,
                lastOutcome = CommandOutcome.Failed(run.folder, run.command, UiText.Res(R.string.error_manual_timeout)),
            )
        }
    }

    fun cancelManualRun() {
        watchJob?.cancel()
        _state.update { it.copy(manualRun = null) }
    }

    fun clearOutcome() {
        _state.update { it.copy(lastOutcome = null) }
    }

    /** The running copy's log through root, else the last 25 lines in the active (or last run) folder's status file. */
    suspend fun readLog(): Result<LogText> {
        if (root.isAvailable()) {
            root.readFile(ScriptFiles.RUN_LOG).getOrNull()?.takeIf { it.isNotBlank() }?.let {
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
        val text = folders.readFile(folder, ScriptFiles.REPORT) ?: return null
        return ReportText(folder, text, System.currentTimeMillis()).also { _report.value = it }
    }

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
        const val FAILED_MARKER = "failed"
        const val STATE_POLL_MS = 5_000L
        const val MANUAL_POLL_MS = 2_000L
        const val MANUAL_WATCH_MS = 10 * 60_000L
        const val MEMORY_SAMPLES = 120
        const val MILLIS_PER_SECOND = 1_000L
    }
}
