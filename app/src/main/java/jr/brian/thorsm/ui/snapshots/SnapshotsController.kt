package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotsData
import jr.brian.thorsm.data.snapshots.SnapshotsRead
import jr.brian.thorsm.ui.tools.WatchedEmulator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SnapshotsIntent {
    /** Opens the browser on the emulators and makes the list again. */
    data object Open : SnapshotsIntent
    data object Refresh : SnapshotsIntent
    data object Close : SnapshotsIntent

    /** B: closes the confirmation, else goes back to the emulators, else closes the browser. */
    data object Back : SnapshotsIntent
    data class SelectEmulator(val emulator: String) : SnapshotsIntent
    data class FocusEmulator(val emulator: String) : SnapshotsIntent
    data class FocusSnapshot(val id: String) : SnapshotsIntent

    /** Opens the confirmation for one of the selected emulator's snapshots. Ignored while something runs. */
    data class AskRestore(val id: String) : SnapshotsIntent
    data object CancelRestore : SnapshotsIntent

    /** Puts the confirmed snapshot back, then makes the list again. */
    data object ConfirmRestore : SnapshotsIntent
    data object DismissOutcome : SnapshotsIntent

    /** The pane came on screen or left it (another section). */
    data class PaneShown(val shown: Boolean) : SnapshotsIntent

    /** The emulator row that the snapshots closed back to has focus again. */
    data object FocusReturned : SnapshotsIntent
}

/** What the snapshot browser needs from a script ([ServicesSnapshotsSource] in the app); a test passes its own. */
interface SnapshotsSource {
    /** The script's shared state: the version the screens act on, whether a command runs, root, and the last result. */
    val scripts: StateFlow<ScriptSnapshot>

    /** The restore command's id, to tell its results from other commands'. */
    val restoreCommandId: String

    /** The key of an emulator's shared system data in a games line; null when the script has no games choice. */
    val sharedKey: String?

    suspend fun read(folder: String): SnapshotsData
    suspend fun refresh(folder: String, quiet: Boolean): SnapshotsRead
    suspend fun restore(folder: String, snapshot: Snapshot): CommandOutcome?

    /** [folder]'s watch list by id, named after the apps installed here. */
    suspend fun emulators(folder: String): Map<String, WatchedEmulator>
    fun clearOutcome()
}

/**
 * The snapshot browser's flows, apart from the ViewModel so they can be tested: reads the target version's last list
 * when the version changes, makes it again when the browser opens or Refresh is pressed, and runs the confirmed
 * restore, then makes the list again quietly. The bottom screen follows the pane through [focus].
 */
class SnapshotsController(
    private val source: SnapshotsSource,
    private val focus: SnapshotsFocusStore,
    private val scope: CoroutineScope,
    started: SharingStarted = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
) {
    private val browser = MutableStateFlow(SnapshotsBrowser(sharedKey = source.sharedKey))

    val state: StateFlow<SnapshotsUiState> = combine(source.scripts, browser, ::uiState)
        .stateIn(scope, started, uiState(source.scripts.value, browser.value))

    init {
        scope.launch {
            source.scripts.map { it.targetFolder }.distinctUntilChanged().collect { folder ->
                browser.update { it.forFolder(folder) }
                folder?.let { load(it) }
            }
        }
        scope.launch {
            browser.map { it.panelState() }.distinctUntilChanged().collect { focus.show(it) }
        }
    }

    fun onIntent(intent: SnapshotsIntent) {
        when (intent) {
            SnapshotsIntent.Open -> {
                browser.update { it.opened() }
                refresh(quiet = false)
            }
            SnapshotsIntent.Refresh -> refresh(quiet = false)
            SnapshotsIntent.Close -> browser.update { it.closed() }
            SnapshotsIntent.Back -> browser.update { it.back() }
            is SnapshotsIntent.SelectEmulator -> browser.update { it.selecting(intent.emulator) }
            is SnapshotsIntent.FocusEmulator -> browser.update { it.copy(focusedEmulator = intent.emulator) }
            is SnapshotsIntent.FocusSnapshot -> browser.update { it.copy(focused = intent.id) }
            is SnapshotsIntent.AskRestore -> if (current().canRestore) browser.update { it.asking(intent.id) }
            SnapshotsIntent.CancelRestore -> browser.update { it.copy(confirm = null) }
            SnapshotsIntent.ConfirmRestore -> confirmRestore()
            SnapshotsIntent.DismissOutcome -> source.clearOutcome()
            is SnapshotsIntent.PaneShown -> browser.update { it.copy(shown = intent.shown) }
            SnapshotsIntent.FocusReturned -> browser.update { it.copy(focusBack = null) }
        }
    }

    /** The bottom screen stops following a pane that's gone with its ViewModel. */
    fun cleared() {
        focus.show(null)
    }

    private fun uiState(scripts: ScriptSnapshot, browser: SnapshotsBrowser): SnapshotsUiState = browser.uiState(
        busy = scripts.busy != null,
        rootMissing = scripts.rootAvailable == false,
        outcome = scripts.lastOutcome?.takeIf { it.command.id == source.restoreCommandId && it.folder == browser.folder },
    )

    /** The state now, whether or not a screen collects [state]. */
    private fun current(): SnapshotsUiState = uiState(source.scripts.value, browser.value)

    /** Reads [folder]'s last list, without making it again. */
    private suspend fun load(folder: String) {
        val names = source.emulators(folder)
        val data = source.read(folder)
        browser.update { b -> if (b.folder == folder && !b.loading) b.copy(names = names).withData(data, b.error) else b }
    }

    /** Makes the list again and reads it; ignored while it's already being made. */
    private fun refresh(quiet: Boolean) {
        val folder = browser.value.folder ?: return
        if (browser.value.loading) return
        browser.update { it.copy(loading = true, error = null) }
        scope.launch {
            val names = source.emulators(folder)
            val read = source.refresh(folder, quiet)
            browser.update { b -> if (b.folder == folder) b.copy(names = names).withData(read.data, read.error) else b }
        }
    }

    private fun confirmRestore() {
        val asked = browser.value
        val folder = asked.folder ?: return
        val snapshot = asked.emulator(asked.selected)?.snapshot(asked.confirm) ?: return
        if (!current().canRestore) {
            browser.update { it.copy(confirm = null) }
            return
        }
        browser.update { it.copy(confirm = null, restoring = snapshot) }
        scope.launch {
            try {
                source.restore(folder, snapshot)
            } finally {
                browser.update { it.copy(restoring = null) }
            }
            // The restore added a pre-restore snapshot: show it. Quietly, so the restore's result stays on screen.
            refresh(quiet = true)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
