package jr.brian.thorsm.ui.tools.sync

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.conf.SyncConf
import jr.brian.thorsm.data.conf.SyncLines
import jr.brian.thorsm.data.conf.SyncLink
import jr.brian.thorsm.data.games.GameUnit
import jr.brian.thorsm.data.profile.SyncSpec
import jr.brian.thorsm.data.sync.SyncGroupStatus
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

sealed interface SyncIntent {
    /** The card came on screen: read the settings again and ask SaveScript how the groups are doing. */
    data object Refresh : SyncIntent

    /** Link a game: opens the editor on its first step. */
    data object OpenEditor : SyncIntent
    data class PickGame(val key: String) : SyncIntent

    /** B: one step back, out of the editor from its first step, or closes the Unlink question. */
    data object Back : SyncIntent
    data object CloseEditor : SyncIntent
    data object RetryGames : SyncIntent

    /** Link on the review (or Start). */
    data object Link : SyncIntent
    data class SetPaused(val id: String, val paused: Boolean) : SyncIntent
    data class AskUnlink(val id: String) : SyncIntent
    data class AskUndo(val id: String) : SyncIntent
    data object ConfirmUndo : SyncIntent
    data object CancelUndo : SyncIntent
    data object ConfirmUnlink : SyncIntent
    data object CancelUnlink : SyncIntent

    /** Needs a look: opens the conflict pane for the group. */
    data class OpenConflict(val id: String) : SyncIntent
    data object CloseConflict : SyncIntent

    /**
     * The user picked whose save wins (the conflict pane's onPick, or Sync now): copies [source]'s save into the other
     * app. In the conflict pane, a save that looks smaller first asks for [ConfirmShrink].
     */
    data class PickWinner(val id: String, val source: String) : SyncIntent

    /** On the review: the user picked whose save the first sync copies. */
    data class PickSource(val source: String) : SyncIntent

    /** The user confirmed the smaller-save warning (review or conflict pane); only then is FORCE sent. */
    data object ConfirmShrink : SyncIntent
    data object DismissMessage : SyncIntent

    /** The card moved focus where [SyncUiState.focus] asked. */
    data object FocusDone : SyncIntent
}

/** The games list's units for the editor, and why it couldn't be made (null when it was). */
data class SyncGames(val units: List<GameUnit>, val error: UiText?)

/** What the Sync groups card needs from a script ([ServicesSyncSource] in the app); a test passes its own. */
interface SyncSource {
    val scripts: StateFlow<ScriptSnapshot>
    val spec: SyncSpec

    /** [folder]'s version knows save sync. */
    suspend fun supported(folder: String): Boolean

    /** [folder]'s settings text (the settings file, else the example); null with neither. */
    suspend fun settings(folder: String): String?

    /** The apps of [spec]'s family, named after their installed apps (not installed: no label). */
    suspend fun apps(folder: String): List<WatchedEmulator>

    /** [folder]'s last games list; made again first when [refresh], or when there's none yet. */
    suspend fun games(folder: String, refresh: Boolean): SyncGames

    /** Rewrites [folder]'s settings file with [edit]; null when written, else why not. */
    suspend fun write(folder: String, edit: (String) -> String): UiText?

    /** Runs `sync status` and reads it, by group id; null when it couldn't be read. */
    suspend fun status(folder: String): Map<String, SyncGroupStatus>?

    /**
     * Copies group [id]'s save from [source] into the other app (`sync request`, with `FORCE 1` when [force]); null
     * when it ran, else why not.
     */
    suspend fun request(folder: String, id: String, source: String, force: Boolean = false): UiText?

    /**
     * Undo last sync for group [id] (`sync request` with `UNDO 1`): SaveScript puts back only that game in the last
     * sync's target. Null when it ran, else why not.
     */
    suspend fun undo(folder: String, id: String): UiText?

    /** The -presync snapshots whose sync was undone ([undoneSnapshots] of SaveScript's log); empty when unreadable. */
    suspend fun undone(folder: String): Set<String>
}

/**
 * The Sync groups card's flows, apart from the ViewModel so they can be tested: reads the version's sync lines when the
 * target version changes or the card comes back, finds the games both apps have for the editor, and writes the links.
 */
class SyncController(
    private val source: SyncSource,
    private val scope: CoroutineScope,
    started: SharingStarted = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
) {
    private val local = MutableStateFlow(SyncUiState(available = true))
    private var lines: SyncLines? = null
    private var names: Map<String, String> = emptyMap()
    private var report: Map<String, SyncGroupStatus>? = null
    private var syncing: String? = null

    /** The -presync snapshots whose sync was undone: a row whose LAST names one has nothing left to undo. */
    private var undone: Set<String> = emptySet()

    /** Groups whose last `sync request` failed, so a row with no sync yet offers Sync now. */
    private var failedRequests: Set<String> = emptySet()

    val state: StateFlow<SyncUiState> = combine(source.scripts, local) { scripts, s ->
        s.copy(busy = s.busy || scripts.busy != null, watcherRunning = scripts.active.running)
    }.stateIn(scope, started, local.value)

    init {
        scope.launch {
            source.scripts.map { it.targetFolder }.distinctUntilChanged().collect { folder ->
                lines = null
                report = null
                local.update { SyncUiState(available = true, folder = folder) }
                folder?.let { load(it, withStatus = true) }
            }
        }
    }

    fun onIntent(intent: SyncIntent) {
        when (intent) {
            SyncIntent.Refresh -> local.value.folder?.let { f -> scope.launch { load(f, withStatus = true) } }
            SyncIntent.OpenEditor -> openEditor(refresh = true)
            SyncIntent.RetryGames -> openEditor(refresh = true)
            is SyncIntent.PickGame -> local.update { s ->
                val editor = s.editor ?: return@update s
                val candidate = editor.candidates.firstOrNull { it.key == intent.key } ?: return@update s
                val only = candidate.onlySide?.emulator?.id
                s.copy(editor = editor.copy(chosen = intent.key, step = SyncStep.REVIEW, source = only, shrinkConfirmed = false))
            }
            is SyncIntent.PickSource -> local.update { s ->
                val editor = s.editor?.takeIf { it.step == SyncStep.REVIEW && !it.linking } ?: return@update s
                if (editor.chosenCandidate?.side(intent.source) == null) return@update s
                s.copy(editor = editor.copy(source = intent.source, shrinkConfirmed = false))
            }
            SyncIntent.ConfirmShrink -> confirmShrink()
            SyncIntent.Back -> local.update(::back)
            SyncIntent.CloseEditor -> local.update { if (it.editor?.linking == true) it else it.copy(editor = null, focus = SyncFocus.Link) }
            SyncIntent.Link -> link()
            is SyncIntent.SetPaused -> edit(SyncFocus.Row(intent.id)) { conf -> SyncConf.withPaused(conf, source.spec, intent.id, intent.paused) }
            is SyncIntent.AskUnlink -> local.update { it.copy(confirmUnlink = intent.id) }
            SyncIntent.CancelUnlink -> local.update { it.copy(confirmUnlink = null) }
            SyncIntent.ConfirmUnlink -> {
                val id = local.value.confirmUnlink ?: return
                local.update { it.copy(confirmUnlink = null) }
                edit(SyncFocus.Link) { conf -> SyncConf.withoutGroup(conf, source.spec, id) }
            }
            is SyncIntent.AskUndo -> local.update { it.copy(confirmUndo = intent.id) }
            SyncIntent.CancelUndo -> local.update { it.copy(confirmUndo = null) }
            SyncIntent.ConfirmUndo -> undo()
            is SyncIntent.OpenConflict -> local.update { it.copy(conflict = intent.id) }
            SyncIntent.CloseConflict -> local.update(::closeConflict)
            is SyncIntent.PickWinner -> pickWinner(intent.id, intent.source)
            SyncIntent.DismissMessage -> local.update { it.copy(message = null, focus = it.focus ?: SyncFocus.Link) }
            SyncIntent.FocusDone -> local.update { it.copy(focus = null) }
        }
    }

    private fun back(s: SyncUiState): SyncUiState {
        val editor = s.editor
        return when {
            s.confirmUnlink != null -> s.copy(confirmUnlink = null)
            s.confirmUndo != null -> s.copy(confirmUndo = null)
            s.shrinkPick != null && s.picking == null -> s.copy(shrinkPick = null)
            s.conflict != null -> closeConflict(s)
            editor == null -> s
            editor.linking -> s
            editor.step == SyncStep.REVIEW -> s.copy(editor = editor.copy(step = SyncStep.GAME))
            else -> s.copy(editor = null, focus = SyncFocus.Link)
        }
    }

    /** Out of the conflict pane, back to its row; not while its copy runs. */
    private fun closeConflict(s: SyncUiState): SyncUiState =
        if (s.picking != null || s.conflict == null) s else s.copy(conflict = null, shrinkPick = null, focus = SyncFocus.Row(s.conflict))

    private suspend fun load(folder: String, withStatus: Boolean) {
        val supported = source.supported(folder)
        val apps = source.apps(folder)
        val read = source.settings(folder)?.let { SyncConf.read(it, source.spec) }
        lines = read
        if (names.isEmpty() && read?.groups?.isNotEmpty() == true) {
            names = source.games(folder, refresh = false).units.mapNotNull { u -> u.name?.let { u.key to it } }.toMap()
        }
        publish(folder) { it.copy(supported = supported, apps = apps, masterOn = read?.enabled ?: true) }
        if (withStatus && supported && read?.groups?.any { !it.paused } == true) {
            report = source.status(folder)
            undone = undone + source.undone(folder)
            publish(folder) { it }
        }
    }

    /** Applies [change] to the state for [folder] and rebuilds the rows. A state for another folder is left alone. */
    private fun publish(folder: String, change: (SyncUiState) -> SyncUiState) {
        local.update { s ->
            if (s.folder != folder) return@update s
            val next = change(s)
            next.copy(groups = lines?.let { syncRows(it, next.apps, names, report, syncing, undone, failedRequests) }.orEmpty())
        }
    }

    private fun openEditor(refresh: Boolean) {
        val now = local.value
        val folder = now.folder ?: return
        if (!now.canLink) return
        local.update { it.copy(editor = SyncEditor(loading = true), linked = null) }
        scope.launch {
            val games = source.games(folder, refresh)
            names = names + games.units.mapNotNull { u -> u.name?.let { u.key to it } }
            val apps = local.value.apps
            val candidates = syncCandidates(games.units, apps, lines)
            val allLinked = candidates.isEmpty() && syncCandidates(games.units, apps, null).isNotEmpty()
            local.update { s -> s.copy(editor = s.editor?.copy(loading = false, candidates = candidates, error = games.error, allLinked = allLinked)) }
        }
    }

    private fun link() {
        val now = local.value
        val folder = now.folder ?: return
        val editor = now.editor ?: return
        val candidate = editor.chosenCandidate ?: return
        val from = editor.source ?: return
        if (!editor.canLink) return
        // canLink already holds a smaller-looking source back until the user confirms it.
        val force = editor.looksSmaller && editor.shrinkConfirmed
        local.update { it.copy(editor = editor.copy(linking = true, error = null)) }
        scope.launch {
            val games = source.scripts.value.profile.games
            val watch = source.scripts.value.profile.watchList
            var id: String? = null
            val error = if (games == null || watch == null) {
                UiText.Res(R.string.sync_link_unavailable)
            } else {
                source.write(folder) { conf ->
                    val next = SyncConf.nextId(conf, source.spec).also { id = it }
                    SyncConf.withGroup(conf, source.spec, games, watch, next, candidate.apps.map { SyncLink(it.id, candidate.key) })
                }
            }
            val linked = id
            if (error != null || linked == null) {
                local.update { s -> s.copy(editor = s.editor?.copy(linking = false, error = error)) }
                return@launch
            }
            load(folder, withStatus = false)
            val synced = runSync(folder, linked, from, force)
            local.update { it.copy(editor = null, linked = linked.takeIf { synced }, focus = SyncFocus.Row(linked)) }
        }
    }

    private fun undo() {
        val now = local.value
        val folder = now.folder ?: return
        val row = now.group(now.confirmUndo) ?: return
        if (row.undo == null) return
        local.update { it.copy(confirmUndo = null, busy = true, linked = null) }
        scope.launch {
            val error = try {
                source.undo(folder, row.id)
            } finally {
                publish(folder) { it.copy(busy = false) }
            }
            if (error == null) undone = undone + source.undone(folder) + listOfNotNull(row.undo.second)
            publish(folder) { it.copy(message = error, focus = SyncFocus.Row(row.id)) }
            load(folder, withStatus = true)
        }
    }

    /**
     * The winner picked in the conflict pane, or Sync now on a row. In the pane, a save that looks smaller than the one
     * it replaces waits for [SyncIntent.ConfirmShrink]; Sync now goes straight on (SaveScript holds a shrink itself).
     */
    private fun pickWinner(id: String, from: String) {
        val now = local.value
        if (now.busy) return
        val row = now.group(id)
        if (now.conflict == id && row != null && row.pickLooksSmaller(from)) {
            local.update { it.copy(shrinkPick = from) }
            return
        }
        sync(id, from, force = false)
    }

    /** The user confirmed the smaller-save warning: on the review Link may run, in the conflict pane the copy runs. */
    private fun confirmShrink() {
        val now = local.value
        val editor = now.editor
        if (editor != null) {
            if (editor.looksSmaller && !editor.linking) local.update { it.copy(editor = editor.copy(shrinkConfirmed = true)) }
            return
        }
        val id = now.conflict ?: return
        val from = now.shrinkPick ?: return
        local.update { it.copy(shrinkPick = null) }
        sync(id, from, force = true)
    }

    /** Sync now on a failed row, or the winner picked in the conflict pane; the pane closes once it ran. */
    private fun sync(id: String, from: String, force: Boolean) {
        val now = local.value
        val folder = now.folder ?: return
        if (now.busy) return
        val fromPane = now.conflict == id
        if (fromPane) local.update { it.copy(picking = from, shrinkPick = null) }
        scope.launch {
            runSync(folder, id, from, force)
            local.update { s -> s.copy(picking = null, conflict = if (fromPane) null else s.conflict, focus = SyncFocus.Row(id)) }
        }
    }

    /** Runs `sync request` for group [id] from [from] (with FORCE when [force]); true when it ran. */
    private suspend fun runSync(folder: String, id: String, from: String, force: Boolean): Boolean {
        syncing = id
        publish(folder) { it.copy(busy = true, linked = null) }
        val error = try {
            source.request(folder, id, from, force)
        } finally {
            syncing = null
        }
        failedRequests = if (error == null) failedRequests - id else failedRequests + id
        publish(folder) { it.copy(busy = false, message = error?.let { e -> UiText.Res(R.string.sync_request_failed, listOf(e)) }) }
        load(folder, withStatus = true)
        return error == null
    }

    /** Writes [change] to the settings, then puts focus on [focus]; a success clears the last error. */
    private fun edit(focus: SyncFocus, change: (String) -> String) {
        val folder = local.value.folder ?: return
        local.update { it.copy(linked = null) }
        scope.launch {
            val error = source.write(folder, change)
            local.update { it.copy(message = error, focus = focus) }
            load(folder, withStatus = true)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
