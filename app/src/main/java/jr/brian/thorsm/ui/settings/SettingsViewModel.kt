package jr.brian.thorsm.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.root.RootShell
import jr.brian.thorsm.data.settings.AppSettings
import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.data.settings.StartMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val snapshot: ScriptSnapshot = ScriptSnapshot(),
    val installRoot: String = "",
    val rootError: String? = null,
    val options: ScriptOptions = ScriptOptions(),
)

/** What the script's installed versions can do that Settings offers, read from their files. */
data class ScriptOptions(
    /** An installed version can start without its menu, so "Start without the menu" shows. */
    val skipMenu: Boolean = false,
)

sealed interface SettingsIntent {
    data class SetDefaultPackage(val value: DefaultPackage) : SettingsIntent
    data class SetStartMode(val value: StartMode) : SettingsIntent
    data class SetStartWithoutMenu(val enabled: Boolean) : SettingsIntent
    data class SetLivePoll(val seconds: Int) : SettingsIntent
    data class SetSecondDisplay(val enabled: Boolean) : SettingsIntent
    data class SetReleaseAlerts(val enabled: Boolean) : SettingsIntent
    data class SetRestartIfStopped(val enabled: Boolean) : SettingsIntent
    data class GrantStorage(val packageName: String) : SettingsIntent
    data object Refresh : SettingsIntent
}

@HiltViewModel(assistedFactory = SettingsViewModel.Factory::class)
class SettingsViewModel @AssistedInject constructor(
    @Assisted private val profileId: String,
    private val store: SettingsStore,
    repositories: ScriptRepositories,
    private val root: RootShell,
) : ViewModel() {
    private val services = repositories.get(profileId)
    private val repository = services.scripts
    private val folders = services.folders

    /** Read again only when the installed versions change, not on every status poll. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val options: Flow<ScriptOptions> = repository.state.map { snapshot -> snapshot.versions.map { it.folderName } }
        .distinctUntilChanged()
        .mapLatest { names -> ScriptOptions(skipMenu = names.any { folders.takesWindowSkip(it) }) }
        .onStart { emit(ScriptOptions()) }

    val state: StateFlow<SettingsUiState> = combine(store.settingsFor(profileId), repository.state, options) { s, snapshot, options ->
        SettingsUiState(s, snapshot, folders.root.absolutePath, root.lastError, options)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        // Start from what is already known, so the first frame doesn't report a missing root shell.
        SettingsUiState(snapshot = repository.state.value, installRoot = folders.root.absolutePath, rootError = root.lastError),
    )

    /** Whether the control panel belongs on the bottom display; null until the setting is read. */
    val useSecondDisplay: StateFlow<Boolean?> = store.settings.map<AppSettings, Boolean?> { it.useSecondDisplay }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onIntent(intent: SettingsIntent) {
        viewModelScope.launch {
            when (intent) {
                is SettingsIntent.SetDefaultPackage -> store.setDefaultPackage(intent.value, profileId)
                is SettingsIntent.SetStartMode -> store.setStartMode(intent.value, profileId)
                is SettingsIntent.SetStartWithoutMenu -> store.setStartWithoutMenu(intent.enabled, profileId)
                is SettingsIntent.SetLivePoll -> store.setLivePollSeconds(intent.seconds)
                is SettingsIntent.SetSecondDisplay -> store.setUseSecondDisplay(intent.enabled)
                is SettingsIntent.SetReleaseAlerts -> store.setReleaseAlerts(intent.enabled, profileId)
                is SettingsIntent.SetRestartIfStopped -> store.setRestartIfStopped(intent.enabled, profileId)
                is SettingsIntent.GrantStorage -> repository.grantStorageWithRoot(intent.packageName)
                SettingsIntent.Refresh -> repository.refresh()
            }
        }
    }


    @AssistedFactory
    interface Factory {
        fun create(profileId: String): SettingsViewModel
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
