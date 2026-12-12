package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.data.games.GameKind
import jr.brian.thorsm.data.games.GamesSnapshot
import jr.brian.thorsm.data.games.PcLocation

/** One thing SaveScript can back up for an emulator (a game, its shared data or a memory card), as screens show it. */
data class GameRow(
    /** What the games line holds for it. */
    val key: String,
    val kind: GameKind,
    /** Its name, or null with none: screens show [key] (a Switch title id, a save folder's name). */
    val name: String?,
    val bytes: Long,
    /** When it was last played (its data last changed), in milliseconds since 1970. */
    val playedAtMillis: Long,
    /** Where its data is on the device. */
    val path: String,
    /** In the list, but ThorSM hasn't shown it before. */
    val new: Boolean,
    /** In the saved games line, so SaveScript backs it up. */
    val ticked: Boolean,
    /** The Wine container a PC game's saves are in ([PcLocation.container]); null for every other kind. */
    val container: String? = null,
    /** Its name is a folder that doesn't say which game it is (an engine's or a publisher's, like RenPy). */
    val guessed: Boolean = false,
    /** A PC game's name that SaveScript found (a Steam manifest, an engine's game folder), not its save folder's name. */
    val realName: Boolean = false,
    /** In the saved games line but no longer in the list: its container (or save folder) is gone for now. */
    val gone: Boolean = false,
    /** What screens call [container] ([containerNames]); null for every other kind, or before it's worked out. */
    val containerName: UiText? = null,
) {
    val label: String get() = name ?: key

    /** The emulator's shared system data rather than one game. */
    val shared: Boolean get() = kind == GameKind.SHARED
}

/** One emulator's games: what SaveScript can back up, what the settings file picks, and what's new. */
data class GamesState(
    val emulator: String,
    /** New ones first, then the most recently played, then by name. */
    val rows: List<GameRow> = emptyList(),
    /** No games line yet: nothing of this emulator is backed up until a choice is saved. */
    val noChoiceYet: Boolean = true,
    /**
     * The version folder has a games list that covers this emulator (`GamesList.covers`);
     * without one, an empty [rows] says nothing about the emulator's saves.
     */
    val listed: Boolean = false,
    /** When SaveScript made this emulator's part of the list, in milliseconds since 1970; null without one. */
    val listedAtMillis: Long? = null,
    /** What SaveScript found for this emulator; null when the list doesn't say (older SaveScript). */
    val scan: EmulatorScan? = null,
    /** The list is being made again; [rows] holds the last one meanwhile. */
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: UiText? = null,
    /** The emulator runs PC games in Wine containers (the profile's PC emulators): rows are grouped by container. */
    val pc: Boolean = false,
) {
    val total: Int get() = rows.size
    val tickedCount: Int get() = rows.count { it.ticked }
    val tickedBytes: Long get() = rows.filter { it.ticked }.sumOf { it.bytes }
    val newCount: Int get() = rows.count { it.new }

    /** New games that aren't backed up, which the card and the bottom screen point out. */
    val newUntickedCount: Int get() = rows.count { it.new && !it.ticked }

    /** Every key in the list: what a save passes as listed, and what viewing the list marks as shown. */
    val keys: Set<String> get() = rows.mapTo(LinkedHashSet()) { it.key }

    /** What a picker starts with: the saved choice, or before the first save the shared data alone. */
    val startSelection: Set<String>
        get() = rows.filter { if (noChoiceYet) it.shared else it.ticked }.mapTo(LinkedHashSet()) { it.key }
}

/** Every emulator's [GamesState], by id in [GamesSnapshot.chosen]'s order. */
fun GamesSnapshot.states(): Map<String, GamesState> = chosen.mapValues { (emulator, keys) ->
    val seenKeys = seen[emulator].orEmpty()
    val ticked = keys.orEmpty().toSet()
    val pc = emulator in pcEmulators
    val units = list?.unitsOf(emulator).orEmpty()
    val rows = units.map { unit ->
        val location = unit.pcLocation
        GameRow(
            key = unit.key,
            kind = unit.kind,
            name = unit.name,
            bytes = unit.bytes,
            playedAtMillis = unit.mtime * MILLIS_PER_SECOND,
            path = unit.path,
            new = unit.key !in seenKeys,
            ticked = unit.key in ticked,
            container = location?.container,
            guessed = location?.let { isGuessedName(it, unit.name) } == true,
            realName = location?.let { isRealName(it, unit.name) } == true,
        )
    }
    // A PC game whose container is gone stays in the list, so it can still be unticked.
    val listed = units.mapTo(HashSet()) { it.key }
    val gone = if (!pc || list == null) emptyList() else keys.orEmpty().filter { it !in listed }.mapNotNull(::goneRow)
    GamesState(
        emulator = emulator,
        pc = pc,
        rows = withContainerNames(rows.sortedWith(ROW_ORDER) + gone),
        noChoiceYet = keys == null,
        listed = list?.covers(emulator) == true,
        listedAtMillis = list?.scannedAt(emulator)?.times(MILLIS_PER_SECOND),
        scan = list?.scans?.get(emulator),
    )
}

private const val MILLIS_PER_SECOND = 1_000L

private val ROW_ORDER = compareByDescending<GameRow> { it.new }
    .thenByDescending { it.playedAtMillis }
    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }

/** A ticked PC game the list no longer has: named by its folder, with no size or time. Null for a key that isn't one. */
private fun goneRow(key: String): GameRow? {
    val location = PcLocation.of(key) ?: return null
    return GameRow(
        key = key,
        kind = GameKind.PC,
        name = folderName(location),
        bytes = 0,
        playedAtMillis = 0,
        path = "",
        new = false,
        ticked = true,
        container = location.container,
        guessed = isGuessedFolder(location),
        gone = true,
    )
}

/** [rows] with each PC game's [GameRow.containerName], worked out from all of them together. */
private fun withContainerNames(rows: List<GameRow>): List<GameRow> {
    if (rows.none { it.container != null }) return rows
    val names = containerNames(rows)
    return rows.map { row -> row.container?.let { row.copy(containerName = names[it]) } ?: row }
}
