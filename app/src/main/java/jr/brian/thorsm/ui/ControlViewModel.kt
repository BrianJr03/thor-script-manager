package jr.brian.thorsm.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.apps.PackageNames
import jr.brian.thorsm.data.code.CodeFocus
import jr.brian.thorsm.data.code.CodeFocusStore
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.data.meminfo.MemoryMonitor
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.progress.RunProgressRepository
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.data.settings.StartMode
import jr.brian.thorsm.domain.NotRunningYet
import jr.brian.thorsm.domain.StartModes
import jr.brian.thorsm.domain.StartNewVersion
import jr.brian.thorsm.ui.panel.PanelLiveCard
import jr.brian.thorsm.ui.panel.panelLiveCard
import jr.brian.thorsm.ui.performance.ScriptUsage
import jr.brian.thorsm.ui.performance.ScriptUsageMonitors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A start that would stop another running version, waiting for the user to confirm. */
data class PendingStart(val folder: String, val command: ScriptCommandSpec, val runningFolder: String)

data class ControlUiState(
    val snapshot: ScriptSnapshot = ScriptSnapshot(),
    val memory: List<MemInfo> = emptyList(),
    val pendingStart: PendingStart? = null,
    /** The Code section is open on the top screen: the panel explains its focused line instead. */
    val codeOpen: Boolean = false,
    val codeFocus: CodeFocus? = null,
    /** An installed version newer than the active one isn't running yet (see [StartNewVersion.newerInstalledThanActive]). */
    val notRunningYet: NotRunningYet? = null,
    /** App names for the packages the script's status lines mention, to show in their place (see [PackageNames]). */
    val appNames: Map<String, String> = emptyMap(),
    /** The mode the one Start button runs in (Settings' Start mode), for a script with more than one. */
    val startMode: StartMode = StartMode.PLUS,
    /** The script's own CPU and memory, for the panel's script use card; null when the panel doesn't show it. */
    val usage: ScriptUsage? = null,
)

/** A snapshot with [appNames] for the [packages] its status lines mention. */
private data class NamedSnapshot(
    val snapshot: ScriptSnapshot = ScriptSnapshot(),
    val packages: Set<String> = emptySet(),
    val appNames: Map<String, String> = emptyMap(),
)

/** The packages named in what the script wrote: the last command's result and each version's status line. */
private fun ScriptSnapshot.statusPackages(): Set<String> =
    (listOfNotNull(lastOutcome?.scriptText) + versions.mapNotNull { it.status?.state }).flatMapTo(mutableSetOf(), PackageNames::findIn)

sealed interface ControlIntent {
    /** Runs [command] for [folder]; a start runs in the chosen [ControlUiState.startMode] ([StartModes.resolve]). */
    data class Run(val folder: String, val command: ScriptCommandSpec) : ControlIntent
    data object ConfirmStart : ControlIntent
    data object CancelStart : ControlIntent
    data object StopWatching : ControlIntent
    data object DismissOutcome : ControlIntent

    /** Hide on the "isn't running yet" notice: hidden for [tag] until a newer version is installed. */
    data class HideNotRunningYet(val tag: String) : ControlIntent
    data object Refresh : ControlIntent

    /** The script stopped unexpectedly: run the same start as last time. */
    data object StartAgain : ControlIntent
}

/**
 * Runs script commands for the Active screen, a script's page in Browse and the control panel. Starting a version
 * while a different one runs asks first, since only one copy can run system-wide and the new start stops the old one.
 */
@HiltViewModel(assistedFactory = ControlViewModel.Factory::class)
class ControlViewModel @AssistedInject constructor(
    @Assisted private val profileId: String,
    repositories: ScriptRepositories,
    memoryMonitor: MemoryMonitor,
    codeFocus: CodeFocusStore,
    private val settings: SettingsStore,
    private val appLabels: AppLabels,
    usageMonitors: ScriptUsageMonitors,
) : ViewModel() {
    private val services = repositories.get(profileId)
    private val repository = services.scripts
    private val pending = MutableStateFlow<PendingStart?>(null)
    private val startMode = settings.startMode(profileId).stateIn(viewModelScope, SharingStarted.Eagerly, StartMode.PLUS)

    /**
     * The snapshot with app names for its status lines, looked up off the main thread only when the packages they
     * mention change. Together, so a new status line never shows its package names first.
     */
    private val named = repository.state
        .scan(NamedSnapshot()) { last, snapshot ->
            val packages = snapshot.statusPackages()
            val names = if (packages == last.packages) last.appNames else appLabels.names(packages)
            NamedSnapshot(snapshot, packages, names)
        }
        .drop(1)

    /**
     * The snapshot, with the newer installed version that isn't running yet: pre-releases from the release list, and
     * none at or below the tag the user hid.
     */
    private val script = combine(
        named,
        services.releases.state,
        settings.hiddenNotRunningTag(profileId),
    ) { withNames, releases, hidden ->
        val snapshot = withNames.snapshot
        val prereleases = StartNewVersion.prereleaseTags(releases.releases)
        val notRunningYet = StartNewVersion.newerInstalledThanActive(snapshot.versions, snapshot.active, snapshot.profile, prereleases, hidden)
        Triple(snapshot, notRunningYet, withNames.appNames)
    }

    /**
     * The script's use, read (with Performance's readings, one poll) only for a script whose panel shows the script
     * use card instead of the memory card.
     */
    private val usage: Flow<ScriptUsage?> =
        usageMonitors.get(profileId)?.usage?.takeIf { services.profile.capabilities.panelLiveCard() == PanelLiveCard.SCRIPT_USE }
            ?: flowOf(null)

    val state: StateFlow<ControlUiState> = combine(
        script,
        combine(memoryMonitor.memory, usage, ::Pair),
        pending,
        combine(codeFocus.open, codeFocus.focused, ::Pair),
        startMode,
    ) { (snapshot, notRunningYet, appNames), (memory, usage), start, (open, focus), mode ->
        ControlUiState(snapshot, memory, start, open, focus, notRunningYet, appNames, mode, usage)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ControlUiState())

    fun onIntent(intent: ControlIntent) {
        when (intent) {
            is ControlIntent.Run -> run(intent.folder, intent.command)
            ControlIntent.ConfirmStart -> pending.value?.let {
                pending.value = null
                launchRun(it.folder, it.command)
            }
            ControlIntent.CancelStart -> pending.value = null
            ControlIntent.StopWatching -> repository.stopWatching()
            ControlIntent.DismissOutcome -> repository.clearOutcome()
            is ControlIntent.HideNotRunningYet -> viewModelScope.launch { settings.hideNotRunning(profileId, intent.tag) }
            ControlIntent.Refresh -> viewModelScope.launch { repository.refresh() }
            ControlIntent.StartAgain -> viewModelScope.launch { repository.startAgain() }
        }
    }

    private fun run(folder: String, asked: ScriptCommandSpec) {
        val snapshot = repository.state.value
        val command = StartModes.resolve(snapshot.profile, asked, startMode.value)
        val running = snapshot.active.activeFolder
        if (command.isStart && snapshot.startReplaces(folder) && running != null) {
            pending.value = PendingStart(folder, command, running)
        } else {
            launchRun(folder, command)
        }
    }

    /**
     * Runs [command]: a long one (Back up now) with its progress in the background in a version that writes it
     * ([RunProgressRepository.runCommand]), any other the usual way. A long one is ignored while another long run
     * starts or goes on (its button is off then): it's claimed here, before anything async, so a quick second tap
     * never starts a second run.
     */
    private fun launchRun(folder: String, command: ScriptCommandSpec) {
        val progress = services.progress?.takeIf { it.commandOf(command) != null }
        if (progress == null) {
            viewModelScope.launch { repository.run(folder, command) }
        } else if (progress.claim()) {
            viewModelScope.launch { progress.runCommand(folder, command, subject = null, claimed = true) }
        }
    }


    @AssistedFactory
    interface Factory {
        fun create(profileId: String): ControlViewModel
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
