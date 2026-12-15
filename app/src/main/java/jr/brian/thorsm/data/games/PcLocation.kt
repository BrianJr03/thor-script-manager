package jr.brian.thorsm.data.games

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText

/**
 * Where a PC game's save folder (a [GameKind.PC] unit) lives: SaveScript keys it `<container>:<path in drive_c>`.
 * The container never holds a `:`, so the key splits at its first one. The path leaves out `users/<Wine user>/`, so
 * the same game's path is the same in GameHub Lite, GameNative and DroidDeck (`AppData/Roaming/Balatro`).
 */
data class PcLocation(
    /**
     * The Wine prefix the folder is in: `containers/0`, `virtual_containers/7281`, `xuser-STEAM_2379780`,
     * `compatdata/4689340`, ..., or `steam` for DroidDeck's own Steam userdata (save-script #79).
     */
    val container: String,
    /** The folder inside the prefix's `drive_c`: `AppData/Roaming/Balatro`, `users/Public/Documents/<X>`, ... */
    val path: String,
) {
    companion object {
        private const val SEPARATOR = ':'

        /** The location in a PC unit's [key], or null when it has no container or no path. */
        fun of(key: String): PcLocation? {
            val at = key.indexOf(SEPARATOR)
            if (at <= 0 || at == key.lastIndex) return null
            return PcLocation(key.substring(0, at), key.substring(at + 1))
        }
    }
}

private val SHARED = Regex("""containers/(\d{1,9})""")
private val OWN = Regex("""virtual_containers/(\d+)""")
private val LOCAL_STEAM = Regex("""virtual_containers/steam_local(.+)""")
private val LOCAL = Regex("""virtual_containers/local_(.+)""")
private val NOT_HEX = Regex("[^0-9A-Fa-f]")
private const val SHORT_ID_LENGTH = 4

/**
 * A GameHub Lite local container, whose id is a uuid that says nothing ([steam]: a local Steam game). [shortId] is the
 * uuid's first characters (`local_2bb1371d-...` is `2bb1`), enough to tell a few apart.
 */
data class LocalContainer(val steam: Boolean, val shortId: String)

/**
 * The Steam app id of a per-game container [id]: GameNative's `xuser-STEAM_2379780` and DroidDeck's
 * `compatdata/2379780` are `2379780`. Null for others, and for a DroidDeck non-Steam game ([shortcutShortId]).
 */
fun steamAppId(id: String): String? =
    STEAM.matchEntire(id)?.groupValues?.get(1) ?: compatdataId(id)?.takeIf { it < FIRST_SHORTCUT_ID }?.toString()

/**
 * For a DroidDeck non-Steam game's container [id] (`compatdata/<n>`, n at least 2^31), its number's last digits
 * (`compatdata/3961488162` is `8162`), enough to tell a few apart; null for every other container.
 */
fun shortcutShortId(id: String): String? =
    compatdataId(id)?.takeIf { it >= FIRST_SHORTCUT_ID }?.toString()?.takeLast(SHORT_ID_LENGTH)

/**
 * [id] holds one Steam game's saves (GameNative's `xuser-STEAM_<appid>`, DroidDeck's `compatdata/<appid>`) or
 * DroidDeck's Steam data (`steam`): the picker gives it a header even with one game in it, so the game shows as a
 * Steam game.
 */
fun isSteamContainer(id: String): Boolean = id == STEAM_DATA_CONTAINER || steamAppId(id) != null

/** The number of DroidDeck's `compatdata/<n>` container [id], or null. `0` is Proton's default prefix, never a game's. */
private fun compatdataId(id: String): Long? =
    COMPATDATA.matchEntire(id)?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it > 0 }

/** [id] as a [LocalContainer]; null for every other kind of container. */
fun localContainer(id: String): LocalContainer? {
    val steam = LOCAL_STEAM.matchEntire(id)
    val match = steam ?: LOCAL.matchEntire(id) ?: return null
    val uuid = match.groupValues[1].replace(NOT_HEX, "").ifEmpty { match.groupValues[1] }
    return LocalContainer(steam = steam != null, shortId = uuid.take(SHORT_ID_LENGTH))
}
private val STEAM = Regex("""xuser-STEAM_(\d+)""")
private val CUSTOM = Regex("""xuser-CUSTOM_GAME_(\d+)""")
private val COMPATDATA = Regex("""compatdata/(\d{1,10})""")

/** Steam gives games added by hand (non-Steam shortcuts) ids from 2^31 up; real app ids are below. */
private const val FIRST_SHORTCUT_ID = 2_147_483_648L

/** DroidDeck's own Steam userdata folders' container (`steam:userdata/<steam id>/<appid>`). */
const val STEAM_DATA_CONTAINER = "steam"

/** DroidDeck's native Linux games' container (`linux:<path in the Linux home>`): no Wine prefix, so no copying. */
const val LINUX_CONTAINER = "linux"

/**
 * A short name for a PC container [id] ([PcLocation.container]): GameHub Lite's shared `containers/0`..`4` are
 * Shared 1..5, its own `virtual_containers/<id>` are Container <id> (or a local game), and GameNative's per-game
 * homes are Steam game <appid> or Custom game <n>. DroidDeck's `compatdata/<id>` is Steam game <appid> or
 * Non-Steam game <short id>, its `steam` container is Steam data and `linux` is Linux games. An id SaveScript may
 * write later is shown as it is.
 */
fun containerLabel(id: String): UiText {
    SHARED.matchEntire(id)?.let { return UiText.Res(R.string.games_container_shared, listOf(it.groupValues[1].toInt() + 1)) }
    OWN.matchEntire(id)?.let { return UiText.Res(R.string.games_container_id, listOf(it.groupValues[1])) }
    if (LOCAL_STEAM.matches(id)) return UiText.Res(R.string.games_container_local_steam)
    if (LOCAL.matches(id)) return UiText.Res(R.string.games_container_local)
    STEAM.matchEntire(id)?.let { return UiText.Res(R.string.games_container_steam, listOf(it.groupValues[1])) }
    CUSTOM.matchEntire(id)?.let { return UiText.Res(R.string.games_container_custom, listOf(it.groupValues[1])) }
    steamAppId(id)?.let { return UiText.Res(R.string.games_container_steam, listOf(it)) }
    shortcutShortId(id)?.let { return UiText.Res(R.string.games_container_shortcut, listOf(it)) }
    if (id == STEAM_DATA_CONTAINER) return UiText.Res(R.string.games_container_steam_data)
    if (id == LINUX_CONTAINER) return UiText.Res(R.string.games_container_linux)
    return UiText.Raw(id)
}
