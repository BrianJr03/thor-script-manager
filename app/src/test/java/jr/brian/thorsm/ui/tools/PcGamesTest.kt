package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.data.games.GameKind
import jr.brian.thorsm.data.games.GameUnit
import jr.brian.thorsm.data.games.GamesList
import jr.brian.thorsm.data.games.GamesSnapshot
import jr.brian.thorsm.data.games.PcLocation
import jr.brian.thorsm.data.games.STEAM_DATA_CONTAINER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** PC games in the games picker: container groups, Guessed and Gone rows, header jumps and ticks. */
class PcGamesTest {
    private val gamehub = WatchedEmulator("gamehub_lite", "gamehub.lite", "GameHub Lite")

    private fun row(container: String?, name: String, ticked: Boolean = false, key: String = "$container:x/$name") =
        GameRow(key, GameKind.PC, name, 1, 1, "/p", new = false, ticked = ticked, container = container)

    private val hollow = row("containers/0", "Hollow Knight", ticked = true)
    private val balatro = row("containers/0", "Balatro")
    private val nier = row("virtual_containers/10521", "NieR_Automata")
    private val dogs = row("virtual_containers/95662", "Watch_Dogs 2", ticked = true)
    private val celeste = row("containers/4", "Celeste")
    private val shared4b = row("containers/4", "Hades")
    private val all = listOf(hollow, balatro, dogs, nier, celeste, shared4b)

    private fun shape(items: List<PickerItem>): List<String> = items.map {
        when (it) {
            is PickerItem.Header -> "# ${it.group.id}"
            is PickerItem.Game -> it.row.label
        }
    }

    @Test
    fun `shared containers get headers and one-game containers share the own header, sorted by name`() {
        assertEquals(
            listOf(
                "# containers/0", "Hollow Knight", "Balatro",
                "# containers/4", "Celeste", "Hades",
                "# ${ContainerGroup.OWN_CONTAINERS}", "NieR_Automata", "Watch_Dogs 2",
            ),
            shape(pickerItems(all, all)),
        )
    }

    @Test
    fun `only one-game containers, or a single container, make a flat list`() {
        val own = listOf(dogs, nier)
        assertEquals(listOf("Watch_Dogs 2", "NieR_Automata"), shape(pickerItems(own, own)))
        val one = listOf(hollow, balatro)
        assertEquals(listOf("Hollow Knight", "Balatro"), shape(pickerItems(one, one)))
    }

    @Test
    fun `steam game containers keep their header with one game in both apps, shortcuts and custom games don't`() {
        val bad = row("compatdata/4689340", "Bad Football")
        val cloud = row(STEAM_DATA_CONTAINER, "Balatro")
        val gta4 = row("compatdata/3855761928", "GTA IV")
        val gta4b = row("compatdata/3855761928", "GTA IV", key = "compatdata/3855761928:y/GTA IV")
        val lone = row("compatdata/3899302187", "Lone shortcut")
        val dd = listOf(gta4, gta4b, bad, cloud, lone)
        assertEquals(
            listOf(
                // By number: the Steam game's appid is smaller than the shortcut's id.
                "# compatdata/4689340", "Bad Football",
                "# compatdata/3855761928", "GTA IV", "GTA IV",
                "# $STEAM_DATA_CONTAINER", "Balatro",
                "# ${ContainerGroup.OWN_CONTAINERS}", "Lone shortcut",
            ),
            shape(pickerItems(dd, dd)),
        )
        // GameNative: a one-game Steam container gets its header too; a custom game shares Own containers.
        val gn = listOf(row("xuser-STEAM_2379780", "Balatro"), row("xuser-CUSTOM_GAME_3", "Watch_Dogs 2"))
        assertEquals(
            listOf("# xuser-STEAM_2379780", "Balatro", "# ${ContainerGroup.OWN_CONTAINERS}", "Watch_Dogs 2"),
            shape(pickerItems(gn, gn)),
        )
        // Only custom games: flat, as before.
        val custom = listOf(row("xuser-CUSTOM_GAME_3", "Watch_Dogs 2"), row("xuser-CUSTOM_GAME_4", "Celeste"))
        assertEquals(listOf("Watch_Dogs 2", "Celeste"), shape(pickerItems(custom, custom)))
        // One container in all is still a flat list, in either app.
        assertEquals(listOf("Bad Football"), shape(pickerItems(listOf(bad), listOf(bad))))
        val oneGn = listOf(row("xuser-STEAM_2379780", "Balatro"))
        assertEquals(listOf("Balatro"), shape(pickerItems(oneGn, oneGn)))
    }

    @Test
    fun `groups come from every row, headers only over what is shown, and a header ticks its whole container`() {
        val items = pickerItems(listOf(balatro, dogs), all)
        assertEquals(listOf("# containers/0", "Balatro", "# ${ContainerGroup.OWN_CONTAINERS}", "Watch_Dogs 2"), shape(items))
        val shared = (items.first() as PickerItem.Header).group
        assertEquals(listOf(hollow.key, balatro.key), shared.keys)
    }

    @Test
    fun `rows without a container come first and have no header`() {
        val plain = row(null, "Shared data", key = "_shared")
        assertEquals("Shared data", shape(pickerItems(listOf(plain) + all, listOf(plain) + all)).first())
    }

    @Test
    fun `L2 and R2 go between headers, or 20 rows without any`() {
        val items = pickerItems(all, all)
        // Headers at 0, 3 and 6.
        assertEquals(3, jumpTarget(items, 0, forward = true))
        assertEquals(6, jumpTarget(items, 4, forward = true))
        assertEquals(items.lastIndex, jumpTarget(items, 6, forward = true))
        assertEquals(3, jumpTarget(items, 5, forward = false))
        assertEquals(0, jumpTarget(items, 3, forward = false))
        assertEquals(0, jumpTarget(items, 0, forward = false))
        val flat = List(30) { PickerItem.Game(row("c/$it", "g$it")) }
        assertEquals(20, jumpTarget(flat, 0, forward = true))
        assertEquals(29, jumpTarget(flat, 15, forward = true))
        assertEquals(0, jumpTarget(flat, 5, forward = false))
    }

    @Test
    fun `A on a header ticks the container, and unticks it once all of it is ticked`() {
        val games = GamesState("gamehub_lite", all, noChoiceYet = false, listed = true, pc = true)
        val keys = listOf(hollow.key, balatro.key)
        val ticked = GamesPicker(gamehub).toggledGroup(keys, games)
        assertTrue(keys.all { it in ticked.selection(games) })
        assertTrue(dogs.key in ticked.selection(games))
        val unticked = ticked.toggledGroup(keys, games)
        assertTrue(keys.none { it in unticked.selection(games) })
        assertTrue(dogs.key in unticked.selection(games))
    }

    @Test
    fun `header counts are of the whole container`() {
        val view = GamesPickerView(GamesPicker(gamehub), GamesState("gamehub_lite", all, noChoiceYet = false, listed = true, pc = true))
        val shared = view.items.filterIsInstance<PickerItem.Header>().first().group
        assertEquals(1, view.tickedCount(shared))
        assertTrue(view.hasHeaders)
    }

    @Test
    fun `engine and publisher folders are guessed names, a game's own folder isn't`() {
        assertTrue(isGuessedFolder(PcLocation("containers/0", "AppData/Roaming/RenPy")))
        assertTrue(isGuessedFolder(PcLocation("v/1", "AppData/Local/Rockstar Games/")))
        assertTrue(isGuessedFolder(PcLocation("v/1", "AppData/Roaming/Godot")))
        assertTrue(isGuessedFolder(PcLocation("virtual_containers/10521", "AppData/Roaming/PlatinumGames")))
        assertFalse(isGuessedFolder(PcLocation("xuser-STEAM_1", "AppData/Roaming/GSE Saves/2379780")))
        assertFalse(isGuessedFolder(PcLocation("v/1", "AppData/Roaming/Goldberg SocialClub Emu Saves/GTA IV")))
        assertFalse(isGuessedFolder(PcLocation("v/1", "AppData/Roaming/Balatro")))
    }

    @Test
    fun `a PC emulator's ticked game that left the list stays as a gone row`() {
        val list = GamesList(
            time = 1,
            version = "0.1.5",
            units = listOf(GameUnit("gamehub_lite", "containers/0:AppData/Roaming/Balatro", GameKind.PC, 10, 5, "/p", "Balatro")),
        )
        val gone = "virtual_containers/2551:AppData/Local/Rockstar Games"
        val chosen = mapOf(
            "gamehub_lite" to listOf("containers/0:AppData/Roaming/Balatro", gone),
            "eden" to listOf("01006F8002326000"),
        )
        val states = GamesSnapshot(list, chosen, emptyMap(), pcEmulators = setOf("gamehub_lite")).states()
        val hub = states.getValue("gamehub_lite")
        assertTrue(hub.pc)
        assertEquals("containers/0", hub.rows.first().container)
        val last = hub.rows.last()
        assertEquals(gone, last.key)
        assertTrue(last.gone && last.ticked && last.guessed)
        assertEquals("Rockstar Games", last.label)
        assertEquals("virtual_containers/2551", last.container)
        // Unticking it drops it from the line at Save: it's in the keys passed as listed.
        assertTrue(gone in hub.keys)
        // Other emulators keep keys the list lacks without showing them.
        assertFalse(states.getValue("eden").pc)
        assertTrue(states.getValue("eden").rows.isEmpty())
    }

    @Test
    fun `a PC emulator with nothing listed has no containers yet`() {
        val games = GamesState("gamehub_lite", listed = true, scan = EmulatorScan.SCANNED, pc = true)
        assertEquals(GamesEmpty.NO_CONTAINERS, GamesPickerView(GamesPicker(gamehub), games).empty)
    }
}
