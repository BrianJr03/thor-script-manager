package jr.brian.thorsm.ui.snapshots

import org.junit.Assert.assertEquals
import org.junit.Test

/** The restore question and snapshot details name each PC game once, not once per save folder (#132). */
class OnePerGameTest {
    private fun game(key: String, name: String?, shared: Boolean = false) = SnapshotGame(key, name, shared)

    @Test
    fun `a pc game's save folders in one container read as one game, in order`() {
        val games = listOf(
            game("compatdata/4689340:AppData/Roaming/Godot", "Bad Football"),
            game("compatdata/3855761928:AppData/Roaming/Goldberg SocialClub Emu Saves/GTA IV", "GTA IV"),
            game("compatdata/3855761928:AppData/Local/Rockstar Games/GTA IV", "GTA IV"),
            game("compatdata/3961488162:AppData/Roaming/Goldberg SocialClub Emu Saves/GTA V", "GTA V"),
            game("compatdata/3961488162:Documents/Rockstar Games/GTA V", "GTA V"),
        )
        assertEquals(listOf("Bad Football", "GTA IV", "GTA V"), onePerGame(games).map { it.name })
    }

    @Test
    fun `the same name in two containers stays twice`() {
        val games = listOf(
            game("virtual_containers/7281:AppData/Roaming/Balatro", "Balatro"),
            game("containers/3:AppData/Roaming/Balatro", "Balatro"),
            game("xuser-STEAM_2379780:AppData/Roaming/Balatro", "Balatro"),
        )
        assertEquals(games, onePerGame(games))
    }

    @Test
    fun `folders without a name are kept, each by its key`() {
        val games = listOf(
            game("compatdata/3855761928:AppData/Roaming/A", null),
            game("compatdata/3855761928:AppData/Roaming/B", null),
        )
        assertEquals(games, onePerGame(games))
    }

    @Test
    fun `other emulators' lists are unchanged, even keys with a colon and the same name`() {
        val games = listOf(
            game("mGBA/Zelda: Minish Cap", "Zelda"),
            game("mGBA/Zelda: Four Swords", "Zelda"),
            game("0004000000055d00", "Mario Kart 7"),
            game("_shared", null, shared = true),
        )
        assertEquals(games, onePerGame(games))
    }
}
