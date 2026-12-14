package jr.brian.thorsm.ui.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppBackupRequest
import jr.brian.thorsm.data.apps.AppBackupsRepository
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.apps.AppList
import jr.brian.thorsm.data.apps.AppsRead
import jr.brian.thorsm.data.progress.ProgressRun
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One script's app backups, shared by Active and Tools ([AppBackupsController] does the work). For a script without
 * them the state stays unavailable and intents do nothing.
 */
@HiltViewModel(assistedFactory = AppBackupsViewModel.Factory::class)
class AppBackupsViewModel @AssistedInject constructor(
    @Assisted profileId: String,
    repositories: ScriptRepositories,
    labels: AppLabels,
    focus: AppBackupsFocusStore,
) : ViewModel() {
    private val controller: AppBackupsController? = repositories.get(profileId).let { services ->
        services.appBackups?.let { AppBackupsController(ServicesAppBackupsSource(services.scripts.state, it, labels), focus, viewModelScope) }
    }

    val state: StateFlow<AppBackupsUiState> = controller?.state ?: MutableStateFlow(AppBackupsUiState()).asStateFlow()

    fun onIntent(intent: AppBackupsIntent) {
        controller?.onIntent(intent)
    }

    @AssistedFactory
    interface Factory {
        fun create(profileId: String): AppBackupsViewModel
    }
}

/** A script's app backups for the picker, from its [repository]. */
class ServicesAppBackupsSource(
    override val scripts: StateFlow<ScriptSnapshot>,
    private val repository: AppBackupsRepository,
    private val labels: AppLabels,
) : AppBackupsSource {
    override val run: StateFlow<ProgressRun?> = repository.run
    override val gameFilesApps: Set<String> = repository.spec.gameFilesApps

    override suspend fun supported(folder: String): Boolean = repository.supported(folder)

    override suspend fun read(folder: String): AppList? = repository.read(folder)

    override suspend fun refresh(folder: String): AppsRead = repository.refresh(folder)

    override suspend fun backups(folder: String): List<AppBackup> = repository.backups(folder)

    override suspend fun labels(packages: List<String>): Map<String, String> = labels.names(packages)

    override suspend fun freeBytes(folder: String): Long? = repository.freeBytes(folder)

    override suspend fun start(folder: String, request: AppBackupRequest): UiText? = repository.start(folder, request)

    override suspend fun resume(folder: String) = repository.resume(folder)

    override fun dismiss() = repository.dismiss()
}

/** The open app backup picker's focus for the bottom screen ([panel]); null while no picker is on screen. */
@Singleton
class AppBackupsFocusStore @Inject constructor() {
    private val _panel = MutableStateFlow<AppBackupsPanelState?>(null)
    val panel: StateFlow<AppBackupsPanelState?> = _panel.asStateFlow()

    fun show(panel: AppBackupsPanelState?) {
        _panel.value = panel
    }
}

/** The bottom screen's view of [AppBackupsFocusStore]. */
@HiltViewModel
class AppBackupsPanelViewModel @Inject constructor(store: AppBackupsFocusStore) : ViewModel() {
    val panel: StateFlow<AppBackupsPanelState?> = store.panel
}
