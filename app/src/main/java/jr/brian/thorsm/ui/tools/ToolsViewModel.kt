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
import jr.brian.thorsm.data.games.GamesSnapshot
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.capabilities
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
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
    /** The list couldn't be made (root failed or was canceled, files not trusted): why, with Try again. */
    val error: UiText? = null,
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
    /** What Send device report did (opened, full report on the clipboard, no browser); shown on the Report card. */
    val deviceReportNote: UiText? = null,
    /** The games picker, over Choose emulators when it was opened from there. */
    val games: GamesPicker? = null,
    /** Ticks kept from games pickers left with B, by emulator. Dropped by Cancel, by Save, and for another version. */
    val gameDrafts: Map<String, Set<String>> = emptyMap(),
    /** The emulator whose games control takes focus back now that its picker has closed. */
    val gamesFocusBack: String? = null,
    /** The games picker is on screen, so the bottom screen shows its focused game. */
    val gamesPickerShown: Boolean = false,
)

data class ToolsUiState(
    val snapshot: ScriptSnapshot = ScriptSnapshot(),
    val report: ReportText? = null,
    val local: ToolsLocal = ToolsLocal(),
    /** The installed apps in the target version's APPS line, by name: the Watched apps card shows their icons. */
    val watched: List<AppEntry> = emptyList(),
    /** The emulators the target version's watch list backs up, installed first; null until it has been read. */
    val watchedEmulators: List<WatchedEmulator>? = null,
    /** The target version's games choice, by emulator id; empty until read, or when the script has none. */
    val games: Map<String, GamesState> = emptyMap(),
    /** What the watched-emulators card and Choose emulators show about games; null when the script has no choice. */
    val gamesOverview: GamesOverview? = null,
    /** The open games picker; null while none is open. */
    val gamesPicker: GamesPickerView? = null,
) {
    val folder: String? get() = snapshot.targetFolder
}

sealed interface ToolsIntent {
    data object RunReport : ToolsIntent
    data object OpenReport : ToolsIntent
    data object CloseReport : ToolsIntent
    data class ShareFailed(val folder: String) : ToolsIntent
    data class DeviceReportSent(val note: UiText) : ToolsIntent
    data object OpenApps : ToolsIntent
    data class ToggleApp(val app: String) : ToolsIntent
    data object SaveApps : ToolsIntent
    data object Restart : ToolsIntent
    data object CloseApps : ToolsIntent
    /** Runs the apps list again after it failed. */
    data object RetryApps : ToolsIntent
    data object OpenEmulators : ToolsIntent
    data class ToggleEmulator(val id: String) : ToolsIntent
    data object SaveEmulators : ToolsIntent
    data object CloseEmulators : ToolsIntent

    /** Makes the games list again (it needs root), then reads it. */
    data object RefreshGames : ToolsIntent

    /**
     * Opens [emulator]'s games picker, picking up a draft if it has one. Opened from Choose emulators, it goes back there
     * when it closes, since that picker stays open under it.
     */
    data class OpenGames(val emulator: String) : ToolsIntent
    data class ToggleGame(val key: String) : ToolsIntent

    /** A on a container's header: ticks all its games ([keys]), or unticks them when they all are. */
    data class ToggleContainer(val keys: List<String>) : ToolsIntent

    /** Ticks (or, with [tick] false, unticks) every game the filter and search show. */
    data class TickShownGames(val tick: Boolean) : ToolsIntent
    data class FilterGames(val filter: GamesFilter) : ToolsIntent
    data class SearchGames(val query: String) : ToolsIntent
    data class FocusGame(val key: String) : ToolsIntent

    /** Saves the picker's ticks as the emulator's games line and closes it. Ignored when nothing is ticked. */
    data object SaveGames : ToolsIntent

    /** Closes the picker and drops its ticks. */
    data object CancelGames : ToolsIntent

    /** B: closes the picker, keeping its ticks as a draft for the next time it opens. */
    data object BackGames : ToolsIntent

    /** The picker's pane came on screen or left it (another section). */
    data class GamesPickerShown(val shown: Boolean) : ToolsIntent

    /** The control that opened a closed games picker has focus again. */
    data object GamesFocusReturned : ToolsIntent
    data object DismissMessage : ToolsIntent
}

/** The games list of [folder] as last read, and what is happening to it. */
private data class GamesLocal(
    val folder: String? = null,
    val snapshot: GamesSnapshot? = null,
    val loading: Boolean = false,
    /** The one emulator whose games are being made again; null while [loading] means all of them. */
    val loadingEmulator: String? = null,
    val error: UiText? = null,
    val saving: Set<String> = emptySet(),
    val saveErrors: Map<String, UiText> = emptyMap(),
) {
    fun states(): Map<String, GamesState> = snapshot?.states().orEmpty().mapValues { (id, state) ->
        state.copy(loading = isLoading(id), saving = id in saving, error = saveErrors[id] ?: error)
    }

    private fun isLoading(emulator: String): Boolean = loading && (loadingEmulator == null || loadingEmulator == emulator)

    /** [emulator]'s state, or an empty one while nothing has been read for it. */
    fun state(emulator: String, states: Map<String, GamesState> = states()): GamesState = states[emulator]
        ?: GamesState(
            emulator,
            loading = isLoading(emulator) || snapshot == null,
            saving = emulator in saving,
            error = saveErrors[emulator] ?: error,
        )

    /** This, when it's [folder]'s; else a fresh one for [folder], since another version has its own list and settings. */
    fun forFolder(folder: String): GamesLocal = if (this.folder == folder) this else GamesLocal(folder)
}

@HiltViewModel(assistedFactory = ToolsViewModel.Factory::class)
class ToolsViewModel @AssistedInject constructor(
    @Assisted profileId: String,
    repositories: ScriptRepositories,
    private val labels: AppLabels,
    private val gamesFocus: GamesFocusStore,
) : ViewModel() {
    private val services = repositories.get(profileId)
    private val repository = services.scripts
    private val folders = services.folders
    private val local = MutableStateFlow(ToolsLocal())
    private val watched = MutableStateFlow<List<AppEntry>>(emptyList())
    private val watchedEmulators = MutableStateFlow<List<WatchedEmulator>?>(null)
    private val hasWatchList = repository.profile.capabilities.watchedEmulators
    private val games = services.games
    private val gamesLocal = MutableStateFlow(GamesLocal())
    private val emulatorsAndGames = combine(watchedEmulators, gamesLocal) { e, g -> e to g }
    /** The open apps picker's wait for its list; a new open or Close stops it. */
    private var appsJob: Job? = null

    val state: StateFlow<ToolsUiState> =
        combine(repository.state, repository.report, local, watched, emulatorsAndGames) { s, r, l, w, (e, g) ->
            uiState(s, r, l, w, e, g)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            // Start from what is already known, so the first frame isn't an empty section.
            uiState(
                repository.state.value, repository.report.value, local.value, watched.value, watchedEmulators.value,
                gamesLocal.value,
            ),
        )

    private fun uiState(
        snapshot: ScriptSnapshot,
        report: ReportText?,
        local: ToolsLocal,
        watched: List<AppEntry>,
        emulators: List<WatchedEmulator>?,
        games: GamesLocal,
    ): ToolsUiState {
        val states = games.states()
        return ToolsUiState(
            snapshot, report, local, watched, emulators, states,
            gamesOverview = if (this.games == null) null else GamesOverview(states, local.gameDrafts, local.gamesFocusBack),
            gamesPicker = local.games?.let { GamesPickerView(it, games.state(it.emulator.id, states)) },
        )
    }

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
                if (games != null) {
                    // Another version has its own settings file: its picker and drafts don't carry over. Not on the
                    // first folder, so a picker the bottom screen asked for while this was starting stays open.
                    val previous = gamesLocal.value.folder
                    if (previous != null && previous != folder) {
                        local.update { it.copy(games = null, gameDrafts = emptyMap(), gamesFocusBack = null) }
                    }
                    readGames(folder)
                    // Then make the list once for this run, if nothing has yet (the app start, the bottom screen).
                    // Its result comes back through the changes below. Not cancelled with this folder's collection.
                    if (folder != null) viewModelScope.launch { games.makeListOnce(folder) }
                }
            }
        }
        if (games != null) {
            // The list was made again, a choice saved or games shown, here or on the bottom screen: read it again,
            // unless a refresh of this screen's own is about to bring it.
            viewModelScope.launch {
                games.changes.drop(1).collect {
                    val shown = gamesLocal.value
                    if (!shown.loading) shown.folder?.let { readGames(it) }
                }
            }
            // The bottom screen's games note asked for a picker for this script: open it once its version is known.
            viewModelScope.launch {
                val folders = repository.state.map { it.targetFolder }.distinctUntilChanged()
                combine(gamesFocus.open, folders) { open, folder -> open to folder }.collect { (open, folder) ->
                    if (open == null || folder == null || open.profileId != repository.profile.id) return@collect
                    if (gamesFocus.take(open)) openGames(folder, open.emulator)
                }
            }
            // The bottom screen shows the open picker's focused game while the picker is on screen.
            viewModelScope.launch {
                combine(local, gamesLocal) { l, g -> l.games?.takeIf { l.gamesPickerShown }?.let { panelState(it, g) } }
                    .distinctUntilChanged()
                    .collect { gamesFocus.show(it) }
            }
        }
        // Runs without root finish when the status file changes; react to the outcome either way.
        viewModelScope.launch {
            // drop(1): an outcome from before this screen opened is not a new result.
            repository.state.map { it.lastOutcome }.distinctUntilChanged().drop(1).collect { outcome ->
                // The apps list is read by the picker that asked for it (openApps).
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
            is ToolsIntent.DeviceReportSent -> local.update { it.copy(deviceReportNote = intent.note) }
            ToolsIntent.OpenApps -> folder?.let { openApps(it) }
            is ToolsIntent.ToggleApp -> local.update { l ->
                val picker = l.apps ?: return@update l
                val selected = if (intent.app in picker.selected) picker.selected - intent.app else picker.selected + intent.app
                l.copy(apps = picker.copy(selected = selected, saved = false))
            }
            ToolsIntent.SaveApps -> saveApps()
            ToolsIntent.Restart -> restart()
            ToolsIntent.RetryApps -> local.value.apps?.let { openApps(it.folder) }
            ToolsIntent.CloseApps -> {
                appsJob?.cancel()
                local.update { it.copy(apps = null) }
            }
            ToolsIntent.OpenEmulators -> folder?.let { openEmulators(it) }
            is ToolsIntent.ToggleEmulator -> local.update { l ->
                val picker = l.emulators?.takeIf { !it.saving } ?: return@update l
                val selected = if (intent.id in picker.selected) picker.selected - intent.id else picker.selected + intent.id
                l.copy(emulators = picker.copy(selected = selected, error = null))
            }
            ToolsIntent.SaveEmulators -> saveEmulators()
            // Nothing was written: the file stays as it was.
            ToolsIntent.CloseEmulators -> local.update { it.copy(emulators = null) }
            ToolsIntent.RefreshGames -> folder?.let { refreshGames(it, local.value.games?.emulator?.id) }
            is ToolsIntent.OpenGames -> folder?.let { openGames(it, intent.emulator) }
            is ToolsIntent.ToggleGame -> updatePicker { picker, games -> picker.toggled(intent.key, games) }
            is ToolsIntent.ToggleContainer -> updatePicker { picker, games -> picker.toggledGroup(intent.keys, games) }
            is ToolsIntent.TickShownGames -> updatePicker { picker, games ->
                picker.withAll(GamesPickerView(picker, games).rows, intent.tick, games)
            }
            is ToolsIntent.FilterGames -> updatePicker { picker, _ -> picker.filtered(intent.filter) }
            is ToolsIntent.SearchGames -> updatePicker { picker, _ -> picker.searched(intent.query) }
            is ToolsIntent.FocusGame -> updatePicker { picker, _ -> picker.copy(focused = intent.key) }
            ToolsIntent.SaveGames -> savePicker()
            ToolsIntent.CancelGames -> closeGames(keepDraft = false)
            ToolsIntent.BackGames -> closeGames(keepDraft = true)
            is ToolsIntent.GamesPickerShown -> local.update { it.copy(gamesPickerShown = intent.shown) }
            ToolsIntent.GamesFocusReturned -> local.update { it.copy(gamesFocusBack = null) }
            ToolsIntent.DismissMessage -> local.update { it.copy(message = null) }
        }
    }

    private fun runKind(folder: String?, kind: CommandKind) {
        val command = repository.profile.firstCommand(kind) ?: return
        folder?.let { viewModelScope.launch { repository.run(it, command) } }
    }

    private fun openApps(folder: String) {
        val list = repository.profile.firstCommand(CommandKind.LIST) ?: return
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            val current = folders.watchedApps(folder).toSet()
            local.update { it.copy(apps = AppsPicker(folder, loading = true, selected = current)) }
            when (val result = awaitAppsList(folder, list)) {
                is AppsListResult.Failed -> local.update { l ->
                    if (l.apps?.folder == folder && l.apps.loading) l.copy(apps = l.apps.copy(loading = false, error = result.message)) else l
                }
                else -> loadApps(folder)
            }
        }
    }

    /**
     * Runs the apps list [command] for [folder] and waits until it's made or can't be: through root, it returns with
     * the run (or fails after [APPS_LIST_TIMEOUT_MS] if the root shell hangs); without root, it waits for the user's run
     * in Run script as Root, and fails when they cancel that. Never [AppsListResult.Waiting].
     */
    private suspend fun awaitAppsList(folder: String, command: ScriptCommandSpec): AppsListResult {
        // Not a child of this wait: cancelling it would leave the repository busy while the root call carries on.
        val run = viewModelScope.async { repository.run(folder, command) }
        val outcome = try {
            withTimeout(APPS_LIST_TIMEOUT_MS) { run.await() }
        } catch (e: TimeoutCancellationException) {
            AppLog.w(TAG, e) { "apps list for $folder took over ${APPS_LIST_TIMEOUT_MS}ms" }
            return AppsListResult.Failed(UiText.Res(R.string.apps_list_timeout))
        }
        val result = outcome?.let(::appsListResult)
            ?: repository.state.map { appsListResult(it, folder, command) }.first { it != AppsListResult.Waiting }
        if (result is AppsListResult.Failed) AppLog.w(TAG) { "apps list for $folder not made: $result" }
        return result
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
        local.update {
            it.copy(emulators = EmulatorsPicker(folder, config.file, spec.enabledKey), emulatorsSaved = false, gamesFocusBack = null)
        }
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
                        val error = UiText.Res(R.string.settings_save_failed, listOf(picker.file, e.message.orEmpty()))
                        l.copy(emulators = l.emulators?.copy(saving = false, error = error))
                    }
                }
            // A new settings file changes what the version folder holds.
            repository.refresh()
        }
    }

    /** The target version's enabled emulators, named, installed first. Empty without a watch list. */
    private suspend fun loadWatchedEmulators(folder: String): List<WatchedEmulator> = enabledEmulators(folders, labels, folder)

    /** Reads [folder]'s last games list, without making it again; nothing without a folder. */
    private suspend fun readGames(folder: String?) {
        val games = games ?: return
        if (folder == null) {
            gamesLocal.value = GamesLocal()
            return
        }
        gamesLocal.update { it.forFolder(folder) }
        val snapshot = games.read(folder)
        gamesLocal.update { l -> if (l.folder == folder) l.copy(snapshot = snapshot) else l }
    }

    /** Makes [emulator]'s games again (the picker's), or every emulator's when null, keeping the last list meanwhile. */
    private fun refreshGames(folder: String, emulator: String?) {
        val games = games ?: return
        if (gamesLocal.value.let { it.folder == folder && it.loading }) return
        gamesLocal.update { it.forFolder(folder).copy(loading = true, loadingEmulator = emulator, error = null) }
        viewModelScope.launch {
            val read = games.refresh(folder, emulator = emulator)
            gamesLocal.update { l ->
                if (l.folder == folder) l.copy(snapshot = read.snapshot, loading = false, loadingEmulator = null, error = read.error) else l
            }
        }
    }

    /** What's seen is the profile's, not the folder's, so it applies to whichever list is shown by then. */
    private fun markGamesSeen(emulator: String) {
        val games = games ?: return
        val keys = gamesLocal.value.states()[emulator]?.keys?.takeIf { it.isNotEmpty() } ?: return
        viewModelScope.launch {
            games.markSeen(emulator, keys)
            gamesLocal.update { l ->
                val snapshot = l.snapshot ?: return@update l
                val seen = snapshot.seen[emulator].orEmpty() + keys
                l.copy(snapshot = snapshot.copy(seen = snapshot.seen + (emulator to seen)))
            }
        }
    }

    /**
     * Writes [ticked] as [emulator]'s games line, then reads the choices again. [onSaved] runs once it's written; a
     * failure shows on the emulator's state instead.
     */
    private fun saveGames(emulator: String, ticked: Set<String>, onSaved: () -> Unit) {
        val games = games ?: return
        val local = gamesLocal.value
        val folder = local.folder ?: return
        val snapshot = local.snapshot ?: return
        val state = local.states()[emulator]?.takeIf { !it.saving } ?: return
        if (ticked.isEmpty()) return
        // In the order the list shows them; keys the list no longer has go last.
        val order = state.rows.map { it.key }.filter { it in ticked } + ticked.filter { it !in state.keys }
        gamesLocal.update { it.copy(saving = it.saving + emulator, saveErrors = it.saveErrors - emulator) }
        viewModelScope.launch {
            val result = games.save(folder, emulator, order, state.keys)
            val error = result.exceptionOrNull()?.let { e ->
                AppLog.w(TAG, e) { "could not save the games of $emulator in $folder" }
                UiText.Res(R.string.settings_save_failed, listOf(repository.profile.config?.file.orEmpty(), e.message.orEmpty()))
            }
            val reread = games.reread(folder, snapshot)
            gamesLocal.update { l ->
                if (l.folder != folder) return@update l
                l.copy(
                    snapshot = l.snapshot?.copy(chosen = reread.chosen, seen = reread.seen),
                    saving = l.saving - emulator,
                    saveErrors = if (error == null) l.saveErrors - emulator else l.saveErrors + (emulator to error),
                )
            }
            if (error == null) onSaved()
            // A new settings file changes what the version folder holds.
            repository.refresh()
        }
    }

    /** Opens [emulator]'s games picker with its draft, if it has one, and makes its list again meanwhile. */
    private fun openGames(folder: String, emulator: String) {
        val info = local.value.emulators?.emulators?.firstOrNull { it.id == emulator }
            ?: watchedEmulators.value?.firstOrNull { it.id == emulator }
            ?: WatchedEmulator(emulator, packageName = "", label = null)
        local.update { it.copy(games = GamesPicker(info, selected = it.gameDrafts[emulator]), gamesFocusBack = null) }
        refreshGames(folder, emulator)
    }

    /** Changes the open picker with its emulator's current games. */
    private fun updatePicker(change: (GamesPicker, GamesState) -> GamesPicker) {
        val games = gamesLocal.value
        local.update { l ->
            val picker = l.games ?: return@update l
            l.copy(games = change(picker, games.state(picker.emulator.id)))
        }
    }

    private fun savePicker() {
        val picker = local.value.games ?: return
        val emulator = picker.emulator.id
        val view = GamesPickerView(picker, gamesLocal.value.state(emulator))
        if (!view.canSave) return
        saveGames(emulator, view.selection) {
            local.update { l ->
                if (l.games?.emulator?.id != emulator) return@update l
                l.copy(games = null, gameDrafts = l.gameDrafts - emulator, gamesFocusBack = emulator)
            }
        }
    }

    /**
     * Closes the picker, back to Choose emulators when it was opened there. With [keepDraft] (B) ticks that differ from
     * the saved choice are kept for the next open; Cancel drops them. The games it listed are no longer new either way.
     */
    private fun closeGames(keepDraft: Boolean) {
        val picker = local.value.games ?: return
        val emulator = picker.emulator.id
        val view = GamesPickerView(picker, gamesLocal.value.state(emulator))
        local.update { l ->
            val drafts = if (keepDraft && view.changed) l.gameDrafts + (emulator to view.selection) else l.gameDrafts - emulator
            l.copy(games = null, gameDrafts = drafts, gamesFocusBack = emulator)
        }
        markGamesSeen(emulator)
    }

    /** The bottom screen's view of the open [picker]. */
    private fun panelState(picker: GamesPicker, games: GamesLocal): GamesPanelState {
        val view = GamesPickerView(picker, games.state(picker.emulator.id))
        val focused = view.focusedRow
        return GamesPanelState(
            emulator = picker.emulator,
            focused = focused,
            focusedTicked = focused != null && focused.key in view.selection,
            unchosen = view.games.listed && view.games.noChoiceYet,
            newUnticked = if (view.showNew) view.games.newUntickedCount else 0,
            showNew = view.showNew,
        )
    }

    override fun onCleared() {
        if (games != null) gamesFocus.show(null)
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
        /** Longer than the apps list takes through root, with time to wait for a background run (the games list). */
        const val APPS_LIST_TIMEOUT_MS = 120_000L
    }
}
