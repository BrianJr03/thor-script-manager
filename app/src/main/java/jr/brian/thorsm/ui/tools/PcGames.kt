package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.games.PcLocation
import jr.brian.thorsm.data.games.containerLabel
import jr.brian.thorsm.data.games.isSteamContainer
import jr.brian.thorsm.data.games.localContainer
import jr.brian.thorsm.data.games.shortcutShortId
import jr.brian.thorsm.data.games.steamAppId

/**
 * Folders whose name says which engine or publisher made the game, not which game it is (`AppData/Roaming/RenPy`), so
 * a game named after one gets the Guessed pill. Goldberg and GSE saves are named by the game's own subfolder instead.
 */
private val GUESSED_FOLDERS = setOf("godot", "renpy", "gse saves", "goldberg socialclub emu saves", "rockstar games", "platinumgames")

private const val PATH_SEPARATOR = '/'

/** The last folder of [location]'s path: what a PC game is called until it has a better name. */
fun folderName(location: PcLocation): String = location.path.trimEnd(PATH_SEPARATOR).substringAfterLast(PATH_SEPARATOR)

/** [location]'s folder is an engine's or a publisher's, so the name ThorSM shows for it is a guess. */
fun isGuessedFolder(location: PcLocation): Boolean = folderName(location).lowercase() in GUESSED_FOLDERS

/** [name] is one SaveScript found for the game (save-script #76), not [location]'s folder name. */
fun isRealName(location: PcLocation, name: String?): Boolean = !name.isNullOrBlank() && name != folderName(location)

/** The game shows by a guess: its folder is an engine's or a publisher's and SaveScript had no real name for it. */
fun isGuessedName(location: PcLocation, name: String?): Boolean = isGuessedFolder(location) && !isRealName(location, name)

/**
 * How well a row's name says which game it is: 2 for a real name, 1 for a folder named after the game (`Balatro`),
 * 0 for a guess or a bare number (a Steam app id folder like GSE Saves' `2379780`).
 */
private fun nameRank(row: GameRow): Int = when {
    row.realName -> 2
    row.guessed || row.label.all { it.isDigit() } -> 0
    else -> 1
}

/** The name that best says which game a container holds: the best [nameRank], then the biggest save. */
private fun bestName(rows: List<GameRow>): String? =
    rows.filter { nameRank(it) > 0 }.maxWithOrNull(compareBy<GameRow>({ nameRank(it) }, { it.bytes }))?.label

/**
 * What screens call each container in [rows]. Most ids say it ([containerLabel]); a local container's uuid doesn't, so
 * it goes by its most likely game ("Local game · GTA IV"): a real name first, then the biggest save ([bestName]). With
 * only guesses it goes by its short id ("Local game 2bb1"), and when two would read the same, both add it. A Steam
 * container names its game the same way ("Steam game · Balatro"), else its app id as before. A DroidDeck non-Steam
 * game goes by its game like a local container ("Non-Steam game · GTA IV", else "Non-Steam game 8162").
 */
fun containerNames(rows: List<GameRow>): Map<String, UiText> {
    val byContainer = rows.filter { it.container != null }.groupBy { it.container!! }
    val games = byContainer.mapValues { (_, inside) -> bestName(inside) }
    val repeated = games.filterKeys { localContainer(it) != null || shortcutShortId(it) != null }.values.filterNotNull()
        .groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    return byContainer.keys.associateWith { id ->
        if (steamAppId(id) != null) {
            return@associateWith games[id]?.let { UiText.Res(R.string.games_container_steam_named, listOf(it)) } ?: containerLabel(id)
        }
        shortcutShortId(id)?.let { short ->
            val game = games[id]
            return@associateWith when {
                game == null -> UiText.Res(R.string.games_container_shortcut, listOf(short))
                game in repeated -> UiText.Res(R.string.games_container_shortcut_named_short, listOf(game, short))
                else -> UiText.Res(R.string.games_container_shortcut_named, listOf(game))
            }
        }
        val local = localContainer(id) ?: return@associateWith containerLabel(id)
        val game = games[id]
        when {
            game == null -> UiText.Res(
                if (local.steam) R.string.games_container_local_steam_short else R.string.games_container_local_short,
                listOf(local.shortId),
            )
            game in repeated -> UiText.Res(
                if (local.steam) R.string.games_container_local_steam_named_short else R.string.games_container_local_named_short,
                listOf(game, local.shortId),
            )
            else -> UiText.Res(
                if (local.steam) R.string.games_container_local_steam_named else R.string.games_container_local_named,
                listOf(game),
            )
        }
    }
}

/** One line of the games picker's list: a container's header, or a game. */
sealed interface PickerItem {
    /** The list key: a game's key, or for a header one no game key can have (it holds a NUL). */
    val key: String

    data class Header(val group: ContainerGroup) : PickerItem {
        override val key: String get() = "\u0000container:${group.id}"
    }

    data class Game(val row: GameRow) : PickerItem {
        override val key: String get() = row.key
    }
}

/**
 * The games of one container with two or more of them ([id] is the container), or of every one-game container
 * together ([own]). [keys] are all of its games, shown or not: A on the header ticks or unticks them all. [label] is
 * the container's name ([containerNames]) when the rows carry one.
 */
data class ContainerGroup(val id: String, val keys: List<String>, val label: UiText? = null) {
    val own: Boolean get() = id == OWN_CONTAINERS

    companion object {
        /** The id of the group of one-game containers; never a container id (those hold no NUL). */
        const val OWN_CONTAINERS = "\u0000own"
    }
}

/**
 * The picker's list for the [shown] rows (filtered and searched), grouped by container the way [all] the emulator's
 * rows are. A container with two or more games gets a header over its games, and the one-game containers share an "Own
 * containers" header after them. A Steam game's container (GameNative's and DroidDeck's) and DroidDeck's Steam data
 * keep their own header even with one game ([isSteamContainer]), so "Steam game · Bad Football" shows. With no
 * container that gets a header, or only one container, it's a flat list with no headers. Rows without a container come first. Headers with nothing shown under them are left out.
 */
fun pickerItems(shown: List<GameRow>, all: List<GameRow>): List<PickerItem> {
    val byContainer = all.filter { it.container != null }.groupBy { it.container!! }
    val grouped = byContainer.filter { (id, rows) -> rows.size > 1 || isSteamContainer(id) }.keys
    if (grouped.isEmpty() || byContainer.size < 2) return shown.map(PickerItem::Game)
    val items = shown.filter { it.container == null }.mapTo(mutableListOf<PickerItem>(), PickerItem::Game)
    grouped.sortedWith(CONTAINER_ORDER).forEach { id ->
        val rows = shown.filter { it.container == id }
        if (rows.isNotEmpty()) {
            val inside = byContainer.getValue(id)
            items += PickerItem.Header(ContainerGroup(id, inside.map { it.key }, inside.firstNotNullOfOrNull { it.containerName }))
            rows.mapTo(items, PickerItem::Game)
        }
    }
    val singles = all.filter { it.container != null && it.container !in grouped }
    val shownSingles = shown.filter { it.container != null && it.container !in grouped }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    if (shownSingles.isNotEmpty()) {
        items += PickerItem.Header(ContainerGroup(ContainerGroup.OWN_CONTAINERS, singles.map { it.key }))
        shownSingles.mapTo(items, PickerItem::Game)
    }
    return items
}

/** `containers/0` .. `containers/4`, then other kinds of id, each kind by its number (`virtual_containers/2551`). */
private val CONTAINER_ORDER = compareBy<String>(
    { it.substringBeforeLast(PATH_SEPARATOR) },
    { it.substringAfterLast(PATH_SEPARATOR).toLongOrNull() ?: Long.MAX_VALUE },
    { it },
)
