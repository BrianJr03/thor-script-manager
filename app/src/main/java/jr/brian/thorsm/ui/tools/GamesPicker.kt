package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.data.games.EmulatorScan

/** Which of an emulator's games the picker lists. */
enum class GamesFilter { ALL, TICKED, UNTICKED, NEW }

/**
 * An open games picker: one emulator's games, ticked in place until Save. B leaves with the ticks kept as a draft that
 * the next open picks up again; Cancel drops them.
 */
data class GamesPicker(
    val emulator: WatchedEmulator,
    /** The ticks so far; null until the first change, which means the start selection ([GamesState.startSelection]). */
    val selected: Set<String>? = null,
    val filter: GamesFilter = GamesFilter.ALL,
    val query: String = "",
    /** Rows changed under the Ticked or Unticked filter: they stay listed until the filter or the search changes. */
    val pinned: Set<String> = emptySet(),
    /** The focused row, whose details the bottom screen shows. */
    val focused: String? = null,
) {
    fun selection(games: GamesState): Set<String> = selected ?: games.startSelection

    /** [key] ticked or unticked. Under the Ticked or Unticked filter it stays listed, so focus doesn't jump. */
    fun toggled(key: String, games: GamesState): GamesPicker {
        val current = selection(games)
        return copy(selected = if (key in current) current - key else current + key, pinned = pinned + key)
    }

    /** Every row in [rows] ticked, or unticked when [tick] is false (Tick shown, Untick shown). */
    fun withAll(rows: List<GameRow>, tick: Boolean, games: GamesState): GamesPicker = withAllKeys(rows.map { it.key }, tick, games)

    /**
     * Every game of a container's header ([keys]) ticked, or all unticked when they already all are (A on the header).
     */
    fun toggledGroup(keys: List<String>, games: GamesState): GamesPicker {
        val current = selection(games)
        return withAllKeys(keys, tick = !keys.all { it in current }, games)
    }

    private fun withAllKeys(keys: List<String>, tick: Boolean, games: GamesState): GamesPicker {
        val current = selection(games)
        return copy(selected = if (tick) current + keys else current - keys.toSet(), pinned = pinned + keys)
    }

    fun filtered(filter: GamesFilter): GamesPicker = copy(filter = filter, pinned = emptySet())

    fun searched(query: String): GamesPicker = copy(query = query, pinned = emptySet())
}

/** Everything the games picker shows: [picker] applied to its emulator's [games]. */
data class GamesPickerView(val picker: GamesPicker, val games: GamesState) {
    val emulator: WatchedEmulator get() = picker.emulator
    val selection: Set<String> = picker.selection(games)

    /** New pills and the New filter wait for a first choice; before it every game would be new. */
    val showNew: Boolean get() = !games.noChoiceYet
    val filter: GamesFilter get() = if (picker.filter == GamesFilter.NEW && !showNew) GamesFilter.ALL else picker.filter

    /** The rows the filter and the search let through, in [GamesState.rows]' order. */
    val rows: List<GameRow> = games.rows.filter { row ->
        val inFilter = when (filter) {
            GamesFilter.ALL -> true
            GamesFilter.TICKED -> row.key in selection
            GamesFilter.UNTICKED -> row.key !in selection
            GamesFilter.NEW -> row.new
        }
        (inFilter || row.key in picker.pinned) && row.matches(picker.query)
    }

    /** Every row listed is ticked: the one tick button then unticks them ("Untick shown") instead of ticking them. */
    val allShownTicked: Boolean get() = rows.isNotEmpty() && rows.all { it.key in selection }

    val total: Int get() = games.total
    val selectedCount: Int get() = games.rows.count { it.key in selection }
    val selectedBytes: Long get() = games.rows.filter { it.key in selection }.sumOf { it.bytes }
    val newCount: Int get() = games.newCount

    /** How many rows each filter lists, without the search. */
    fun count(filter: GamesFilter): Int = when (filter) {
        GamesFilter.ALL -> total
        GamesFilter.TICKED -> selectedCount
        GamesFilter.UNTICKED -> total - selectedCount
        GamesFilter.NEW -> newCount
    }

    /** The filters offered: New only once something has been chosen. */
    val filters: List<GamesFilter> get() = GamesFilter.entries.filter { it != GamesFilter.NEW || showNew }

    val showSearch: Boolean get() = total >= SEARCH_FROM

    /** Save writes something: at least one game ticked, and not already saving. It stays usable while the list updates. */
    val canSave: Boolean get() = selectedCount > 0 && !games.saving

    /** What the picker shows while the list is made again: a bar over the last list, or a centered indicator without one. */
    val progress: GamesProgress
        get() = when {
            !games.loading -> GamesProgress.IDLE
            games.rows.isNotEmpty() -> GamesProgress.UPDATING
            else -> GamesProgress.LOADING
        }

    /** The ticks differ from what is saved (or, before a first save, from the default). */
    val changed: Boolean get() = selection != games.startSelection

    val focusedRow: GameRow? get() = games.rows.firstOrNull { it.key == picker.focused }

    /** Why the list is empty when it is (and nothing is loading): what SaveScript found, or no saves at all. */
    val empty: GamesEmpty?
        get() = when {
            games.rows.isNotEmpty() -> if (rows.isEmpty()) GamesEmpty.NO_MATCH else null
            !games.listed -> GamesEmpty.NO_LIST
            games.scan == EmulatorScan.NOT_INSTALLED -> GamesEmpty.NOT_INSTALLED
            games.scan == EmulatorScan.NO_FOLDER -> GamesEmpty.NO_FOLDER
            games.scan == EmulatorScan.DISABLED -> GamesEmpty.DISABLED
            games.pc -> GamesEmpty.NO_CONTAINERS
            else -> GamesEmpty.NO_SAVES
        }

    /** [rows] as the list shows them: grouped under container headers for a PC emulator with shared containers. */
    val items: List<PickerItem> = pickerItems(rows, games.rows)

    /** The list has container headers, so L2/R2 jump between them. */
    val hasHeaders: Boolean get() = items.any { it is PickerItem.Header }

    /** How many of [group]'s games are ticked. */
    fun tickedCount(group: ContainerGroup): Int = group.keys.count { it in selection }

    companion object {
        /** The search box shows from this many games. */
        const val SEARCH_FROM = 10
    }
}

/** Whether a games picker's list is being made again, and whether it has a last list to show meanwhile. */
enum class GamesProgress {
    IDLE,

    /** The last list shows, with a bar and "Updating the list…" above it. */
    UPDATING,

    /** No list to show yet: a centered indicator with a short note. */
    LOADING,
}

/** Why a games list has no rows. */
enum class GamesEmpty { NO_LIST, NOT_INSTALLED, NO_FOLDER, DISABLED, NO_SAVES, NO_CONTAINERS, NO_MATCH }

/** [query] is in the row's name or key, ignoring case; a blank query matches every row. */
fun GameRow.matches(query: String): Boolean {
    val q = query.trim()
    return q.isEmpty() || key.contains(q, ignoreCase = true) || name?.contains(q, ignoreCase = true) == true
}

/** What the watched-emulators card and Choose emulators show about each emulator's games. */
data class GamesOverview(
    val states: Map<String, GamesState>,
    /** Ticks kept from a picker left with B, by emulator; not saved. */
    val drafts: Map<String, Set<String>> = emptyMap(),
    /** The emulator whose games control gets focus back, after its picker closed. */
    val focusBack: String? = null,
) {
    /** How many of [emulator]'s listed games are ticked: in its draft when it has one, else in the saved choice. */
    fun tickedCount(emulator: String): Int {
        val state = states[emulator] ?: return 0
        val draft = drafts[emulator] ?: return state.tickedCount
        return state.rows.count { it.key in draft }
    }

    /**
     * Whether [emulator] needs a first choice: SaveScript lists games (so it reads the games lines) and backs up nothing
     * of it until then. Not for one SaveScript found nothing to back up for.
     */
    fun needsChoice(emulator: WatchedEmulator): Boolean {
        val state = states[emulator.id] ?: return false
        if (!state.listed || !state.noChoiceYet) return false
        return when (state.scan) {
            EmulatorScan.SCANNED -> true
            null -> emulator.installed
            else -> false
        }
    }

    /** The line above Choose emulators for the [enabled] emulators, or null before SaveScript lists games. */
    fun summary(enabled: List<WatchedEmulator>): GamesSummary? {
        val listed = enabled.mapNotNull { e -> states[e.id]?.takeIf { it.listed }?.let { e to it } }
        if (listed.isEmpty()) return null
        val unchosen = listed.count { (e, _) -> needsChoice(e) }
        val newUnticked = listed.sumOf { (_, s) -> if (s.noChoiceYet) 0 else s.newUntickedCount }
        return when {
            unchosen > 0 -> GamesSummary.Unchosen(unchosen)
            newUnticked > 0 -> GamesSummary.NewNotBackedUp(newUnticked)
            else -> GamesSummary.BackingUp(listed.sumOf { (_, s) -> s.rows.count { it.ticked && !it.shared } })
        }
    }
}

/**
 * The card's [GamesOverview.summary] for the [enabled] emulators when it warns (games to choose first, else new games
 * left out), with the first emulator it's about, whose games the bottom screen's note opens. Null when it doesn't warn
 * or there's no games list yet.
 */
fun GamesOverview.note(enabled: List<WatchedEmulator>): GamesNote? {
    val summary = summary(enabled) ?: return null
    val first = when (summary) {
        is GamesSummary.Unchosen -> enabled.firstOrNull { needsChoice(it) }
        is GamesSummary.NewNotBackedUp -> enabled.firstOrNull { e ->
            states[e.id]?.let { it.listed && !it.noChoiceYet && it.newUntickedCount > 0 } == true
        }
        is GamesSummary.BackingUp -> null
    } ?: return null
    return GamesNote(summary, first.id)
}

/** A warning [summary] of the games choice, and the [emulator] to open first. */
data class GamesNote(val summary: GamesSummary, val emulator: String)

/** The card's one-line sum-up of the games choice. */
sealed interface GamesSummary {
    /** [emulators] emulators have no games chosen, so nothing of theirs is backed up. */
    data class Unchosen(val emulators: Int) : GamesSummary

    data class NewNotBackedUp(val games: Int) : GamesSummary

    data class BackingUp(val games: Int) : GamesSummary
}
