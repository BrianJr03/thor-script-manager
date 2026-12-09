package jr.brian.thorsm.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.code.CodeFocus
import jr.brian.thorsm.data.code.CodeFocusStore
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.data.meminfo.MemoryMonitor
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.domain.NotRunningYet
import jr.brian.thorsm.domain.StartNewVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
)

sealed interface ControlIntent {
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
) : ViewModel() {
    private val services = repositories.get(profileId)
    private val repository = services.scripts
    private val pending = MutableStateFlow<PendingStart?>(null)

    /**
     * The snapshot, with the newer installed version that isn't running yet: pre-releases from the release list, and
     * none at or below the tag the user hid.
     */
    private val script = combine(
        repository.state,
        services.releases.state,
        settings.hiddenNotRunningTag(profileId),
    ) { snapshot, releases, hidden ->
        val prereleases = StartNewVersion.prereleaseTags(releases.releases)
        snapshot to StartNewVersion.newerInstalledThanActive(snapshot.versions, snapshot.active, snapshot.profile, prereleases, hidden)
    }

    val state: StateFlow<ControlUiState> = combine(
        script,
        memoryMonitor.memory,
        pending,
        codeFocus.open,
        codeFocus.focused,
    ) { (snapshot, notRunningYet), memory, start, open, focus ->
        ControlUiState(snapshot, memory, start, open, focus, notRunningYet)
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

    private fun run(folder: String, command: ScriptCommandSpec) {
        val snapshot = repository.state.value
        val running = snapshot.active.activeFolder
        if (command.isStart && snapshot.startReplaces(folder) && running != null) {
            pending.value = PendingStart(folder, command, running)
        } else {
            launchRun(folder, command)
        }
    }

    private fun launchRun(folder: String, command: ScriptCommandSpec) {
        viewModelScope.launch { repository.run(folder, command) }
    }


    @AssistedFactory
    interface Factory {
        fun create(profileId: String): ControlViewModel
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
