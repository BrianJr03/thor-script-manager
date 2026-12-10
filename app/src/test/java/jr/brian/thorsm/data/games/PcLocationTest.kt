package jr.brian.thorsm.data.games

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PcLocationTest {
    @Test
    fun `a key splits at its first colon`() {
        assertEquals(
            PcLocation("virtual_containers/7281", "AppData/Roaming/Balatro"),
            PcLocation.of("virtual_containers/7281:AppData/Roaming/Balatro"),
        )
        // A later colon belongs to the path.
        assertEquals(PcLocation("xuser-STEAM_1", "Documents/a:b"), PcLocation.of("xuser-STEAM_1:Documents/a:b"))
        assertEquals(
            PcLocation("xuser-STEAM_2379780", "Program Files (x86)/Steam/userdata/352814189/2379780"),
            PcLocation.of("xuser-STEAM_2379780:Program Files (x86)/Steam/userdata/352814189/2379780"),
        )
    }

    @Test
    fun `a key without a container or a path has no location`() {
        assertNull(PcLocation.of("Balatro"))
        assertNull(PcLocation.of(":AppData/Roaming/Balatro"))
        assertNull(PcLocation.of("containers/0:"))
        assertNull(PcLocation.of(""))
    }

    @Test
    fun `only pc units have a location`() {
        val pc = GameUnit("gamehub_lite", "containers/0:AppData/Roaming/Balatro", GameKind.PC, 1, 1, "/x", null)
        assertEquals(PcLocation("containers/0", "AppData/Roaming/Balatro"), pc.pcLocation)
        assertNull(pc.copy(kind = GameKind.SAVE).pcLocation)
    }

    @Test
    fun `container labels`() {
        assertEquals(UiText.Res(R.string.games_container_shared, listOf(1)), containerLabel("containers/0"))
        assertEquals(UiText.Res(R.string.games_container_shared, listOf(5)), containerLabel("containers/4"))
        assertEquals(UiText.Res(R.string.games_container_id, listOf("7281")), containerLabel("virtual_containers/7281"))
        assertEquals(
            UiText.Res(R.string.games_container_local_steam),
            containerLabel("virtual_containers/steam_localdecd724b-3e43-4ff0-9081-939dc7b9d869"),
        )
        assertEquals(
            UiText.Res(R.string.games_container_local),
            containerLabel("virtual_containers/local_4f35660c-298e-47e5-8be8-5ac72ccf99ab"),
        )
        assertEquals(UiText.Res(R.string.games_container_steam, listOf("2379780")), containerLabel("xuser-STEAM_2379780"))
        assertEquals(UiText.Res(R.string.games_container_custom, listOf("3")), containerLabel("xuser-CUSTOM_GAME_3"))
    }

    @Test
    fun `an unknown container is shown as it is`() {
        assertEquals(UiText.Raw("components/Gta5_Setting"), containerLabel("components/Gta5_Setting"))
        assertEquals(UiText.Raw("containers/x"), containerLabel("containers/x"))
        assertEquals(UiText.Raw("xuser-STEAM_"), containerLabel("xuser-STEAM_"))
    }
}
