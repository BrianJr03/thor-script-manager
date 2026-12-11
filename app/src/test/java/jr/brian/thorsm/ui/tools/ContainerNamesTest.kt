package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.games.GameKind
import jr.brian.thorsm.data.games.LocalContainer
import jr.brian.thorsm.data.games.PcLocation
import jr.brian.thorsm.data.games.STEAM_DATA_CONTAINER
import jr.brian.thorsm.data.games.containerLabel
import jr.brian.thorsm.data.games.localContainer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Local containers go by their most likely game, or their short id (#125); other containers keep their label. */
class ContainerNamesTest {
    private val gta4 = "virtual_containers/local_ed496096-b57b-4b7a-bdc6-4fb9733c59a6"
    private val gta5 = "virtual_containers/local_2bb1371d-fc05-4a90-8299-80a06d8d0092"
    private val rockstar = "virtual_containers/local_4cb3268a-e48b-4754-94fd-fe75c1f38d11"
    private val renpy = "virtual_containers/steam_local28c9a595-1d3b-412b-a32a-2bada20478fe"

    private fun row(container: String, name: String, bytes: Long, guessed: Boolean = false) =
        GameRow("$container:x/$name", GameKind.PC, name, bytes, 1, "/p", new = false, ticked = false, container = container, guessed = guessed)

    @Test
    fun `a local container goes by its biggest save that isn't a guess`() {
        val names = containerNames(
            listOf(
                row(gta4, "Rockstar Games", 3_172, guessed = true),
                row(gta4, "GTA IV", 7_763_636),
                row(gta5, "Rockstar Games", 65_508_587, guessed = true),
                row(gta5, "GTA V", 2_269_856),
                row(gta5, "Settings", 1_000),
            ),
        )
        assertEquals(UiText.Res(R.string.games_container_local_named, listOf("GTA IV")), names[gta4])
        assertEquals(UiText.Res(R.string.games_container_local_named, listOf("GTA V")), names[gta5])
    }

    @Test
    fun `only guessed names give the short id`() {
        val names = containerNames(listOf(row(rockstar, "Rockstar Games", 10, guessed = true), row(renpy, "RenPy", 10, guessed = true)))
        assertEquals(UiText.Res(R.string.games_container_local_short, listOf("4cb3")), names[rockstar])
        assertEquals(UiText.Res(R.string.games_container_local_steam_short, listOf("28c9")), names[renpy])
    }

    @Test
    fun `two local containers with the same game both add their short id`() {
        val names = containerNames(listOf(row(gta4, "GTA IV", 10), row(gta5, "GTA IV", 20)))
        assertEquals(UiText.Res(R.string.games_container_local_named_short, listOf("GTA IV", "ed49")), names[gta4])
        assertEquals(UiText.Res(R.string.games_container_local_named_short, listOf("GTA IV", "2bb1")), names[gta5])
    }

    @Test
    fun `other containers keep their label`() {
        val names = containerNames(listOf(row("containers/0", "Balatro", 1), row("xuser-STEAM_2379780", "Balatro", 1)))
        assertEquals(containerLabel("containers/0"), names["containers/0"])
        // A Steam container names its game once one of its saves has a name (save-script #76).
        assertEquals(UiText.Res(R.string.games_container_steam_named, listOf("Balatro")), names["xuser-STEAM_2379780"])
    }

    @Test
    fun `a real name beats a bigger save named by its folder, and a Steam container names its game`() {
        val steam = "xuser-STEAM_3832490"
        val names = containerNames(
            listOf(
                row(gta4, "Rockstar Games", 65_000_000, guessed = true),
                row(gta4, "Settings", 9_000_000),
                row(gta4, "Grand Theft Auto IV", 10).copy(realName = true),
                row(steam, "3832490", 20_480),
                row("xuser-STEAM_1145360", "1145360", 4_096),
            ),
        )
        assertEquals(UiText.Res(R.string.games_container_local_named, listOf("Grand Theft Auto IV")), names[gta4])
        assertEquals(containerLabel("xuser-STEAM_1145360"), names["xuser-STEAM_1145360"])
        // An app id folder alone isn't a name.
        assertEquals(containerLabel(steam), names[steam])
        val named = containerNames(listOf(row(steam, "Antivirus Survivors", 20_480).copy(realName = true)))
        assertEquals(UiText.Res(R.string.games_container_steam_named, listOf("Antivirus Survivors")), named[steam])
    }

    @Test
    fun `droiddeck containers name their game`() {
        val bad = "compatdata/4689340"
        val gtaA = "compatdata/3961488162"
        val gtaB = "compatdata/3855761928"
        val empty = "compatdata/3899302187"
        val names = containerNames(
            listOf(
                row(bad, "Bad Football", 10).copy(realName = true),
                row(gtaA, "GTA IV", 10),
                row(gtaB, "GTA IV", 20),
                row(empty, "Rockstar Games", 10, guessed = true),
                row(STEAM_DATA_CONTAINER, "Bad Football", 10).copy(realName = true),
            ),
        )
        assertEquals(UiText.Res(R.string.games_container_steam_named, listOf("Bad Football")), names[bad])
        assertEquals(UiText.Res(R.string.games_container_shortcut_named_short, listOf("GTA IV", "8162")), names[gtaA])
        assertEquals(UiText.Res(R.string.games_container_shortcut_named_short, listOf("GTA IV", "1928")), names[gtaB])
        assertEquals(UiText.Res(R.string.games_container_shortcut, listOf("2187")), names[empty])
        assertEquals(UiText.Res(R.string.games_container_steam_data), names[STEAM_DATA_CONTAINER])
        val one = containerNames(listOf(row(gtaA, "GTA IV", 10)))
        assertEquals(UiText.Res(R.string.games_container_shortcut_named, listOf("GTA IV")), one[gtaA])
    }

    @Test
    fun `a real name is never guessed`() {
        val renpy = PcLocation("virtual_containers/steam_local28c9", "AppData/Roaming/RenPy")
        assertTrue(isGuessedName(renpy, null))
        assertTrue(isGuessedName(renpy, "RenPy"))
        assertFalse(isGuessedName(renpy, "Doki Doki Literature Club"))
        assertTrue(isRealName(renpy, "Doki Doki Literature Club"))
        assertFalse(isRealName(PcLocation("x", "AppData/Roaming/Balatro"), "Balatro"))
    }

    @Test
    fun `local container ids`() {
        assertEquals(LocalContainer(steam = false, shortId = "2bb1"), localContainer(gta5))
        assertEquals(LocalContainer(steam = true, shortId = "28c9"), localContainer(renpy))
        assertNull(localContainer("virtual_containers/2551"))
        assertNull(localContainer("containers/0"))
    }

    @Test
    fun `headers carry the container's name`() {
        val rows = listOf(row(gta4, "GTA IV", 10), row(gta4, "Rockstar Games", 5, guessed = true), row("containers/0", "Balatro", 1))
        val named = rows.map { it.copy(containerName = containerNames(rows)[it.container]) }
        val header = pickerItems(named, named).filterIsInstance<PickerItem.Header>().first { !it.group.own }
        assertEquals(UiText.Res(R.string.games_container_local_named, listOf("GTA IV")), header.group.label)
    }
}
