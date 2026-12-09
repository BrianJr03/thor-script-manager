package jr.brian.thorsm.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ReportText
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppEntry
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.capabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class AppsPicker(
    val folder: String,
    val loading: Boolean = true,
    /** Installed apps by name, the watched ones first. */
    val installed: List<AppEntry> = emptyList(),
    /** Watched apps that aren't installed: left out of the list and dropped from APPS at the next save. */
    val notInstalled: List<String> = emptyList(),
    val selected: Set<String> = emptySet(),
    /** Saved to dropcache.conf; offer to restart so the script reads it. */
    val saved: Boolean = false,
)

data class ToolsLocal(
    val showReport: Boolean = false,
    val apps: AppsPicker? = null,
    val emulators: EmulatorsPicker? = null,
    /** The emulators picker saved; the card says when the script picks it up. Cleared when the picker opens again. */
    val emulatorsSaved: Boolean = false,
    val message: UiText? = null,
    /** Shown in the report viewer when Share failed; cleared when the viewer opens or closes. */
    val shareError: UiText? = null,
)

data class ToolsUiState(
    val snapshot: ScriptSnapshot = ScriptSnapshot(),
    val report: ReportText? = null,
    val local: ToolsLocal = ToolsLocal(),
    /** The installed apps in the target version's APPS line, by name: the Watched apps card shows their icons. */
    val watched: List<AppEntry> = emptyList(),
    /** The emulators the target version's watch list backs up, installed first; null until it has been read. */
    val watchedEmulators: List<WatchedEmulator>? = null,
) {
    val folder: String? get() = snapshot.targetFolder
}

sealed interface ToolsIntent {
    data object RunReport : ToolsIntent
    data object OpenReport : ToolsIntent
    data object CloseReport : ToolsIntent
    data class ShareFailed(val folder: String) : ToolsIntent
    data object OpenApps : ToolsIntent
    data class ToggleApp(val app: String) : ToolsIntent
    data object SaveApps : ToolsIntent
    data object Restart : ToolsIntent
    data object CloseApps : ToolsIntent
    data object OpenEmulators : ToolsIntent
    data class ToggleEmulator(val id: String) : ToolsIntent
    data object SaveEmulators : ToolsIntent
    data object CloseEmulators : ToolsIntent
    data object DismissMessage : ToolsIntent
}

@HiltViewModel(assistedFactory = ToolsViewModel.Factory::class)
class ToolsViewModel @AssistedInject constructor(
    @Assisted profileId: String,
    repositories: ScriptRepositories,
    private val labels: AppLabels,
) : ViewModel() {
    private val services = repositories.get(profileId)
    private val repository = services.scripts
    private val folders = services.folders
    private val local = MutableStateFlow(ToolsLocal())
    private val watched = MutableStateFlow<List<AppEntry>>(emptyList())
    private val watchedEmulators = MutableStateFlow<List<WatchedEmulator>?>(null)
    private val hasWatchList = repository.profile.capabilities.watchedEmulators

    val state: StateFlow<ToolsUiState> =
        combine(repository.state, repository.report, local, watched, watchedEmulators) { s, r, l, w, e ->
            ToolsUiState(s, r, l, w, e)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            // Start from what is already known, so the first frame isn't an empty section.
            ToolsUiState(repository.state.value, repository.report.value, local.value, watched.value, watchedEmulators.value),
        )

    init {
        viewModelScope.launch {
            repository.state.value.targetFolder?.let { if (repository.report.value == null) repository.loadReport(it) }
        }
        viewModelScope.launch {
            repository.state.map { it.targetFolder }.distinctUntilChanged().collect { folder ->
                watched.value = folder?.let { loadWatched(it) }.orEmpty()
                if (hasWatchList) {
                    local.update { it.copy(emulatorsSaved = false) }
                    watchedEmulators.value = folder?.let { loadWatchedEmulators(it) }.orEmpty()
                }
            }
        }
        // Runs without root finish when the status file changes; react to the outcome either way.
        viewModelScope.launch {
            // drop(1): an outcome from before this screen opened is not a new result.
            repository.state.map { it.lastOutcome }.distinctUntilChanged().drop(1).collect { outcome ->
                if (outcome is CommandOutcome.Done && outcome.command.kind == CommandKind.LIST && local.value.apps != null) {
                    loadApps(outcome.folder)
                }
                if (outcome is CommandOutcome.Done && outcome.command.kind == CommandKind.REPORT) {
                    local.update { it.copy(showReport = true) }
                }
            }
        }
    }

    /** The report file, for sharing; null when the script writes none. */
    fun reportFile(folder: String): File? = repository.profile.reportFile?.let { File(folders.folder(folder), it) }

    fun onIntent(intent: ToolsIntent) {
        val folder = repository.state.value.targetFolder
        when (intent) {
            ToolsIntent.RunReport -> runKind(folder, CommandKind.REPORT)
            ToolsIntent.OpenReport -> local.update { it.copy(showReport = true, shareError = null) }
            ToolsIntent.CloseReport -> local.update { it.copy(showReport = false, shareError = null) }
            is ToolsIntent.ShareFailed -> local.update {
                it.copy(shareError = UiText.Res(R.string.report_share_failed, listOf(intent.folder)))
            }
            ToolsIntent.OpenApps -> folder?.let { openApps(it) }
            is ToolsIntent.ToggleApp -> local.update { l ->
                val picker = l.apps ?: return@update l
                val selected = if (intent.app in picker.selected) picker.selected - intent.app else picker.selected + intent.app
                l.copy(apps = picker.copy(selected = selected, saved = false))
            }
            ToolsIntent.SaveApps -> saveApps()
            ToolsIntent.Restart -> restart()
            ToolsIntent.CloseApps -> local.update { it.copy(apps = null) }
            ToolsIntent.OpenEmulators -> folder?.let { openEmulators(it) }
            is ToolsIntent.ToggleEmulator -> local.update { l ->
                val picker = l.emulators?.takeIf { !it.saving } ?: return@update l
                val selected = if (intent.id in picker.selected) picker.selected - intent.id else picker.selected + intent.id
                l.copy(emulators = picker.copy(selected = selected, error = null))
            }
            ToolsIntent.SaveEmulators -> saveEmulators()
            // Nothing was written: the file stays as it was.
            ToolsIntent.CloseEmulators -> local.update { it.copy(emulators = null) }
            ToolsIntent.DismissMessage -> local.update { it.copy(message = null) }
        }
    }

    private fun runKind(folder: String?, kind: CommandKind) {
        val command = repository.profile.firstCommand(kind) ?: return
        folder?.let { viewModelScope.launch { repository.run(it, command) } }
    }

    private fun openApps(folder: String) {
        val list = repository.profile.firstCommand(CommandKind.LIST) ?: return
        viewModelScope.launch {
            val current = folders.watchedApps(folder).toSet()
            local.update { it.copy(apps = AppsPicker(folder, loading = true, selected = current)) }
            repository.run(folder, list)
        }
    }

    private suspend fun loadApps(folder: String) {
        val installed = folders.installedApps(folder)
        val watched = local.value.apps?.selected ?: folders.watchedApps(folder).toSet()
        // An empty list means the app list couldn't be read: keep every watched app rather than drop them all.
        val missing = if (installed.isEmpty()) emptyList() else watched.filter { it !in installed }.sorted()
        val kept = watched - missing.toSet()
        // Watched apps first (sorted once here, so rows don't jump while ticking), then the rest, each by name.
        val entries = labels.entries((installed + kept).distinct()).sortedByDescending { it.packageName in kept }
        local.update { l ->
            val picker = l.apps?.takeIf { it.folder == folder } ?: AppsPicker(folder)
            l.copy(apps = picker.copy(loading = false, installed = entries, selected = kept, notInstalled = missing))
        }
    }

    private fun saveApps() {
        val picker = local.value.apps ?: return
        viewModelScope.launch {
            folders.writeWatchedApps(picker.folder, picker.selected.sorted())
                .onSuccess {
                    local.update { l -> l.copy(apps = l.apps?.copy(saved = true, notInstalled = emptyList())) }
                    watched.value = loadWatched(picker.folder)
                }
                .onFailure { e ->
                    local.update { it.copy(message = UiText.Res(R.string.tools_apps_save_failed, listOf(e.message.orEmpty()))) }
                }
            repository.refresh()
        }
    }

    private suspend fun loadWatched(folder: String): List<AppEntry> = labels.installed(folders.watchedApps(folder))

    private fun openEmulators(folder: String) {
        val config = repository.profile.config ?: return
        val spec = repository.profile.watchList ?: return
        local.update { it.copy(emulators = EmulatorsPicker(folder, config.file, spec.enabledKey), emulatorsSaved = false) }
        viewModelScope.launch {
            val list = folders.watchList(folder)
            val createsFrom = config.example.takeIf { folders.firstExisting(folder, listOf(config.file)) == null }
            val items = list?.items.orEmpty()
            val emulators = items.named(appNames(items.map { it.packageName }))
            local.update { l ->
                val picker = l.emulators?.takeIf { it.folder == folder && it.loading } ?: return@update l
                l.copy(
                    emulators = picker.copy(
                        createsFrom = createsFrom,
                        loading = false,
                        emulators = emulators,
                        selected = list?.enabled?.map { it.id }?.toSet().orEmpty(),
                        order = items.map { it.id },
                        unknown = list?.unknown.orEmpty(),
                    ),
                )
            }
        }
    }

    private fun saveEmulators() {
        val picker = local.value.emulators?.takeIf { it.canSave } ?: return
        local.update { it.copy(emulators = picker.copy(saving = true, error = null)) }
        viewModelScope.launch {
            folders.writeWatchList(picker.folder, picker.toWrite)
                .onSuccess {
                    local.update { it.copy(emulators = null, emulatorsSaved = true) }
                    watchedEmulators.value = loadWatchedEmulators(picker.folder)
                }
                .onFailure { e ->
                    AppLog.w(TAG, e) { "could not save the watch list of ${picker.folder}" }
                    local.update { l ->
                        val error = UiText.Res(R.string.emulators_save_failed, listOf(picker.file, e.message.orEmpty()))
                        l.copy(emulators = l.emulators?.copy(saving = false, error = error))
                    }
                }
            // A new settings file changes what the version folder holds.
            repository.refresh()
        }
    }

    /** The target version's enabled emulators, named, installed first. Empty without a watch list. */
    private suspend fun loadWatchedEmulators(folder: String): List<WatchedEmulator> {
        val enabled = folders.watchList(folder)?.enabled.orEmpty()
        return enabled.named(appNames(enabled.map { it.packageName }))
    }

    /** The name of each of [packages] that is installed here, by package. */
    private suspend fun appNames(packages: List<String>): Map<String, String> =
        labels.installed(packages.distinct()).associate { it.packageName to it.label }

    /** Starts the version again the way it was last started, so it reads the new APPS line. */
    private fun restart() {
        val picker = local.value.apps ?: return
        val snapshot = repository.state.value
        // The mode it last ran in, else the profile's first start.
        val command = snapshot.active.mode?.let(snapshot.profile::startCommand)
            ?: snapshot.profile.firstCommand(CommandKind.START)
            ?: return
        local.update { it.copy(apps = null) }
        viewModelScope.launch { repository.run(picker.folder, command) }
    }


    @AssistedFactory
    interface Factory {
        fun create(profileId: String): ToolsViewModel
    }

    private companion object {
        const val TAG = "ToolsViewModel"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
