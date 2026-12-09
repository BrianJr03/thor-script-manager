package jr.brian.thorsm.data.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The PARAM.SFO fixtures were made outside ThorSM (a Python script laying out the header, entries, key table and data
 * table as a PSP does), so the reader isn't checked against its own idea of the format.
 */
class GameNamesTest {
    private val english = hex(SFO_DAXTER)

    @Test
    fun `PARAM_SFO's TITLE is the game, and other text keys read too`() {
        assertEquals("Daxter", ParamSfo.title(english))
        assertEquals("Save 1", ParamSfo.text(english, "SAVEDATA_TITLE"))
        assertEquals("MS", ParamSfo.text(english, "CATEGORY"))
        // A number, and a key that isn't there.
        assertNull(ParamSfo.text(english, "PARENTAL_LEVEL"))
        assertNull(ParamSfo.text(english, "DETAIL"))
    }

    @Test
    fun `a UTF-8 Japanese title reads as UTF-8`() {
        assertEquals("モンスターハンター ポータブル", ParamSfo.title(hex(SFO_UTF8_JAPANESE)))
    }

    @Test
    fun `a title in Shift-JIS bytes is decoded as Shift-JIS`() {
        assertEquals("ポケモン", ParamSfo.title(hex(SFO_SHIFT_JIS)))
    }

    @Test
    fun `a TITLE stored as a number is no name`() {
        assertNull(ParamSfo.title(hex(SFO_NUMBER_TITLE)))
    }

    @Test
    fun `broken files are no name, never an error`() {
        assertNull(ParamSfo.title(ByteArray(0)))
        assertNull(ParamSfo.title(english.copyOf(19)))
        // Cut inside the data table, and inside the entries.
        assertNull(ParamSfo.title(english.copyOf(english.size - 8)))
        assertNull(ParamSfo.title(english.copyOf(60)))
        // Not `\0PSF`.
        assertNull(ParamSfo.title(english.copyOf().also { it[1] = 'X'.code.toByte() }))
        // An entry count far past the end, and a data table offset past the end.
        assertNull(ParamSfo.title(english.copyOf().also { it[16] = 0x7F; it[19] = 0x7F }))
        assertNull(ParamSfo.title(english.copyOf().also { it[12] = 0x7F; it[13] = 0x7F }))
        // TITLE's length runs past the end of the file.
        val titleEntry = 20 + 3 * 16
        assertNull(ParamSfo.title(english.copyOf().also { it[titleEntry + 4] = 0x7F; it[titleEntry + 5] = 0x7F }))
        assertNull(ParamSfo.title("not a param.sfo at all, just some text".toByteArray()))
    }

    @Test
    fun `text decoding prefers UTF-8, then Shift-JIS, then UTF-8 anyway`() {
        assertEquals("Pokémon Café", GameText.decode("Pokémon Café".toByteArray()))
        // Half-width katakana: one byte each in Shift-JIS, never valid UTF-8.
        assertEquals("ﾎﾟｹﾓﾝ", GameText.decode(hex("cedfb9d3dd")))
        // A Shift-JIS lead byte with no second byte is neither.
        assertTrue(GameText.decode(hex("418120")).contains('�'))
    }

    @Test
    fun `names are put on one line`() {
        assertEquals("Line one Line two", GameText.clean("  Line one\r\nLine two\t\u0000 "))
    }

    @Test
    fun `SaveScript's own name wins and nothing is read`() {
        val names = GameNames { fail("read $it"); null }
        assertEquals("Emerald", names.nameOf(unit(GameKind.SAVE, "/p/x", name = "Emerald")))
    }

    @Test
    fun `a PSP save is named from its PARAM_SFO`() {
        val folder = "/storage/emulated/0/PSP/SAVEDATA/ULUS10041DATA00"
        val names = GameNames { path -> english.takeIf { path == "$folder/PARAM.SFO" } }
        assertEquals("Daxter", names.nameOf(unit(GameKind.SAVE, folder)))
        assertEquals("Daxter", names.nameOf(unit(GameKind.SAVE, "$folder/")))
    }

    @Test
    fun `a Switch save has nothing to read, so screens show its title id`() {
        val names = GameNames { null }
        assertNull(names.nameOf(unit(GameKind.SAVE, "/storage/emulated/0/x/save/0000000000000000/1/0100F2C0115B6000")))
    }

    @Test
    fun `a memory card goes by its file name`() {
        val names = GameNames { fail("read $it"); null }
        assertEquals("Mcd001.ps2", names.nameOf(unit(GameKind.CARD, "/storage/emulated/0/memcards/Mcd001.ps2")))
        assertEquals("shared_card_1.mcd", names.nameOf(unit(GameKind.CARD, "/storage/emulated/0/memcards/shared_card_1.mcd/")))
    }

    @Test
    fun `states and shared data have no name to find`() {
        val names = GameNames { fail("read $it"); null }
        assertNull(names.nameOf(unit(GameKind.STATE, "/p/s")))
        assertNull(names.nameOf(unit(GameKind.SHARED, "/p/shared")))
    }

    @Test
    fun `a whole list is named`() {
        val list = GamesList(
            1, "0.2.0",
            listOf(unit(GameKind.SAVE, "/psp/A"), unit(GameKind.CARD, "/cards/Mcd002.ps2"), unit(GameKind.SAVE, "/sw/0100")),
        )
        val names = GameNames { path -> english.takeIf { path == "/psp/A/PARAM.SFO" } }
        assertEquals(listOf("Daxter", "Mcd002.ps2", null), names.named(list).units.map { it.name })
    }

    @Test
    fun `root's internal storage path becomes the one apps use`() {
        assertEquals("/storage/emulated/0/PSP/SAVEDATA/A", GameNames.appPath("/data/media/0/PSP/SAVEDATA/A"))
        assertEquals("/storage/emulated/10/x", GameNames.appPath("/data/media/10/x"))
        assertEquals("/storage/1234-ABCD/PSP", GameNames.appPath("/storage/1234-ABCD/PSP"))
        assertEquals("/data/data/org.mupen64plusae.v3.fzurita.pro/files", GameNames.appPath("/data/data/org.mupen64plusae.v3.fzurita.pro/files"))
    }

    private fun unit(kind: GameKind, path: String, name: String? = null) = GameUnit("emu", "key", kind, 1, 1, path, name)

    private fun hex(text: String): ByteArray = text.chunked(2).map { it.toInt(HEX).toByte() }.toByteArray()

    private companion object {
        const val HEX = 16

        /** CATEGORY "MS", PARENTAL_LEVEL 1 (a number), SAVEDATA_TITLE "Save 1", TITLE "Daxter". */
        const val SFO_DAXTER = "00505346010100005400000084000000040000000000040203000000040000000000000009000404040000000400" +
            "000004000000180004020700000008000000080000002700040207000000080000001000000043415445474f525900504152454e5441" +
            "4c5f4c4556454c0053415645444154415f5449544c45005449544c45000000004d530000010000005361766520310000446178746572" +
            "0000"

        /** CATEGORY "MS", TITLE "モンスターハンター ポータブル" in UTF-8. */
        const val SFO_UTF8_JAPANESE = "005053460101000034000000440000000200000000000402030000000400000000000000090004022c00" +
            "00002c0000000400000043415445474f5259005449544c4500004d530000e383a2e383b3e382b9e382bfe383bce3838fe383b3e382bf" +
            "e383bc20e3839de383bce382bfe38396e383ab00"

        /** CATEGORY "MS", TITLE "ポケモン" in Shift-JIS bytes. */
        const val SFO_SHIFT_JIS = "0050534601010000340000004400000002000000000004020300000004000000000000000900040209000000" +
            "0c0000000400000043415445474f5259005449544c4500004d530000837c83508382839300000000"

        /** CATEGORY "MS", TITLE stored as the number 7. */
        const val SFO_NUMBER_TITLE = "00505346010100003400000044000000020000000000040203000000040000000000000009000404040000" +
            "00040000000400000043415445474f5259005449544c4500004d53000007000000"
    }
}
