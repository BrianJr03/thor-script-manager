package jr.brian.thorsm.data.games

import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class GamesConfTest {
    private val spec = requireNotNull(SaveScriptProfile.games)

    @Test
    fun `the line is read the way conf_get reads it`() {
        assertNull(GamesConf.chosen("ENABLED=retroarch\n", spec, "retroarch"))
        assertNull(GamesConf.chosen("#GAMES_retroarch=\"a|b\"\n", spec, "retroarch"))
        // An empty line backs up nothing too.
        assertNull(GamesConf.chosen("GAMES_retroarch=\"\"\n", spec, "retroarch"))
        assertNull(GamesConf.chosen("GAMES_retroarch=\n", spec, "retroarch"))
        assertEquals(listOf("a", "b"), GamesConf.chosen("GAMES_retroarch=\"a|b\"\r\n", spec, "retroarch"))
        assertEquals(listOf("a b, c", "d"), GamesConf.chosen("GAMES_retroarch='a b, c|d' # mine\n", spec, "retroarch"))
        // The last uncommented line wins, and another emulator's line is another emulator's.
        val two = "GAMES_retroarch=\"old\"\nGAMES_ppsspp=\"ULUS10041DATA00\"\nGAMES_retroarch=\"new\"\n"
        assertEquals(listOf("new"), GamesConf.chosen(two, spec, "retroarch"))
        assertEquals(listOf("ULUS10041DATA00"), GamesConf.chosen(two, spec, "ppsspp"))
        assertNull(GamesConf.chosen(two, spec, "ppsspp_free"))
    }

    @Test
    fun `saving the same choice again writes the same bytes, CRLF and comments included`() {
        val conf = "# SaveScript settings\r\nENABLED=retroarch,ppsspp\r\n" +
            "GAMES_retroarch=\"Pokemon Emerald (USA)|_shared|Legend of Zelda, The (USA)\" # picked in ThorSM\r\n" +
            "KEEP=10\r\n"
        val keys = listOf("Pokemon Emerald (USA)", "_shared", "Legend of Zelda, The (USA)")
        val again = GamesConf.withChosen(conf, spec, "retroarch", keys.reversed(), keys.toSet())
        assertEquals(conf, again)
    }

    @Test
    fun `a new choice changes that one line and nothing else`() {
        val conf = "# SaveScript settings\r\nENABLED=retroarch\r\nGAMES_retroarch=\"a|b\" # mine\r\nKEEP=10\r\n"
        val out = GamesConf.withChosen(conf, spec, "retroarch", listOf("b", "c"), setOf("a", "b", "c"))
        assertEquals("# SaveScript settings\r\nENABLED=retroarch\r\nGAMES_retroarch=\"b|c\" # mine\r\nKEEP=10\r\n", out)
    }

    @Test
    fun `the first save adds the line, or fills a commented one`() {
        val plain = "ENABLED=retroarch\nKEEP=10\n"
        assertEquals(
            "ENABLED=retroarch\nKEEP=10\nGAMES_retroarch=\"_shared|Pokemon Emerald (USA)\"\n",
            GamesConf.withChosen(plain, spec, "retroarch", listOf("_shared", "Pokemon Emerald (USA)"), setOf("_shared")),
        )
        val crlf = "ENABLED=retroarch\r\nKEEP=10\r\n"
        assertEquals(
            "ENABLED=retroarch\r\nKEEP=10\r\nGAMES_retroarch=\"_shared\"\r\n",
            GamesConf.withChosen(crlf, spec, "retroarch", listOf("_shared"), setOf("_shared")),
        )
        val commented = "# GAMES_eden=\"0100F2C0115B6000\"\nKEEP=10\n"
        assertEquals(
            "GAMES_eden=\"0100F2C0115B6000|_shared\"\nKEEP=10\n",
            GamesConf.withChosen(commented, spec, "eden", listOf("0100F2C0115B6000", "_shared"), emptySet()),
        )
    }

    @Test
    fun `keys the list doesn't have are kept, unticked listed ones are dropped`() {
        val conf = "GAMES_ppsspp=\"ULUS10041DATA00|ULJM05500GAME|NPUH10091\"\n"
        val out = GamesConf.withChosen(
            conf, spec, "ppsspp",
            ticked = listOf("NPUH10091", "UCUS98632"),
            // ULJM05500GAME's save is gone for now, so the list doesn't have it.
            listed = setOf("ULUS10041DATA00", "NPUH10091", "UCUS98632"),
        )
        assertEquals(listOf("ULJM05500GAME", "NPUH10091", "UCUS98632"), GamesConf.chosen(out, spec, "ppsspp"))
    }

    @Test
    fun `an empty choice is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            GamesConf.withChosen("GAMES_ppsspp=\"a\"\n", spec, "ppsspp", emptyList(), setOf("a"))
        }
    }

    @Test
    fun `keys with spaces, commas and quotes read back exactly`() {
        val keys = listOf("Kirby's Adventure (USA)", "Legend of Zelda, The - A Link to the Past (USA)", " padded ")
        val out = GamesConf.withChosen("", spec, "retroarch", keys, keys.toSet())
        assertEquals(keys, GamesConf.chosen(out, spec, "retroarch"))
        // A double quote in a key: single quotes hold it.
        val quoted = listOf("The \"Best\" Game", "Other")
        val single = GamesConf.withChosen("", spec, "retroarch", quoted, quoted.toSet())
        assertEquals("GAMES_retroarch='The \"Best\" Game|Other'\n", single)
        assertEquals(quoted, GamesConf.chosen(single, spec, "retroarch"))
    }

    @Test
    fun `keys SaveScript can't hold, and emulator ids it would skip, are refused`() {
        val refused = listOf(
            { GamesConf.withChosen("", spec, "retroarch", listOf("a|b"), emptySet()) },
            { GamesConf.withChosen("", spec, "retroarch", listOf("Kirby's \"Best\""), emptySet()) },
            { GamesConf.withChosen("", spec, "retroarch", listOf(""), emptySet()) },
            { GamesConf.withChosen("", spec, "retro arch", listOf("a"), emptySet()) },
            { GamesConf.withChosen("", spec, "..", listOf("a"), emptySet()) },
        )
        refused.forEach { assertThrows(IllegalArgumentException::class.java) { it() } }
    }
}
