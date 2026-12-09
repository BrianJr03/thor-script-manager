package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.WatchListSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchListParserTest {
    private val spec = requireNotNull(SaveScriptProfile.watchList)

    @Test
    fun `the shipped example lists every active EMU_ line and enables them all by name`() {
        val list = WatchListParser.parse(example(), spec)
        assertEquals(EXAMPLE_IDS, list.items.map { it.id })
        assertEquals(WatchItem("retroarch", "com.retroarch"), list.items.first())
        assertEquals("dev.eden.eden_emulator.nightly", list.items.last().packageName)
        assertEquals(EXAMPLE_IDS, list.listed)
        assertFalse(list.all)
        assertEquals(EXAMPLE_IDS, list.enabled.map { it.id })
        assertEquals(emptyList<String>(), list.unknown)
        // Commented-out lines, EXCLUDE_ lines and the format comments are not emulators.
        listOf("citron", "sudachi", "yuzu", "dolphinmmjr", "mupen64plusfz", "myemu").forEach {
            assertFalse(it, list.items.any { item -> item.id == it })
        }
    }

    @Test
    fun `values in double or single quotes, bare, or with a trailing comment`() {
        val conf = """
            EMU_a="com.a|/saves|-"
            EMU_b='com.b|@b_saves|@b_states'
            EMU_c=com.c|/x|-
            EMU_d=com.d   # bare, with a comment
            EMU_e = "com.e|-|-"  # spaces round the =
              EMU_f="com.f"
        """.trimIndent()
        val list = WatchListParser.parse(conf, spec)
        assertEquals(
            listOf("a" to "com.a", "b" to "com.b", "c" to "com.c", "d" to "com.d", "e" to "com.e", "f" to "com.f"),
            list.items.map { it.id to it.packageName },
        )
    }

    @Test
    fun `CRLF lines read the same as LF lines`() {
        val lf = "ENABLED=a,b\nEMU_a=\"com.a|-|-\"\nEMU_b=\"com.b|-|-\"\n"
        val crlf = lf.replace("\n", "\r\n")
        assertEquals(WatchListParser.parse(lf, spec), WatchListParser.parse(crlf, spec))
        assertEquals(listOf("a", "b"), WatchListParser.parse(crlf, spec).listed)
        assertEquals("com.b", WatchListParser.parse(crlf, spec).items.last().packageName)
    }

    @Test
    fun `a line the user added counts, and the last line for an id wins`() {
        val conf = example() + "\n# mine\nEMU_myemu=\"org.my.emu|/data/media/0/MyEmu/saves|-\"\nEMU_retroarch=\"com.retroarch.aarch64|-|-\"\n"
        val list = WatchListParser.parse(conf, spec)
        assertEquals(EXAMPLE_IDS + "myemu", list.items.map { it.id })
        assertEquals("com.retroarch.aarch64", list.items.first { it.id == "retroarch" }.packageName)
        // Not in ENABLED, so the script doesn't back it up yet.
        assertFalse(list.isEnabled("myemu"))
    }

    @Test
    fun `lines the script can't use are skipped`() {
        val conf = """
            EMU_=com.empty|-|-
            EMU_..=com.dots|-|-
            EMU_bad id=com.bad|-|-
            EMU_nopkg="|/saves|-"
            EMU_badpkg="com.bad-pkg|/saves|-"
            #EMU_off="com.off|-|-"
            EXCLUDE_ok="cache"
            EMU_ok="com.ok|-|-"
        """.trimIndent()
        assertEquals(listOf(WatchItem("ok", "com.ok")), WatchListParser.parse(conf, spec).items)
    }

    @Test
    fun `an empty or missing ENABLED means every emulator`() {
        val items = "EMU_a=\"com.a|-|-\"\nEMU_b=\"com.b|-|-\"\n"
        listOf("ENABLED=\n", "ENABLED=\"\"\n", "ENABLED=   # all of them\n", "", "#ENABLED=a\n").forEach { enabled ->
            val list = WatchListParser.parse(enabled + items, spec)
            assertTrue(enabled, list.all)
            assertEquals(enabled, listOf("a", "b"), list.enabled.map { it.id })
            assertTrue(enabled, list.isEnabled("b"))
        }
    }

    @Test
    fun `ENABLED takes commas or spaces, the last line wins, and ids the script would skip are dropped`() {
        val items = "EMU_a=\"com.a|-|-\"\nEMU_b=\"com.b|-|-\"\nEMU_c=\"com.c|-|-\"\n"
        assertEquals(listOf("c", "a"), WatchListParser.parse("ENABLED=c a\n$items", spec).listed)
        assertEquals(listOf("b"), WatchListParser.parse("ENABLED=a\n${items}ENABLED=b\n", spec).listed)
        assertEquals(listOf("a", "c"), WatchListParser.parse("ENABLED=\"a,,c,b;x,..\"\n$items", spec).listed)
        // Not empty, but no usable id: the script backs up nothing.
        val none = WatchListParser.parse("ENABLED=,\n$items", spec)
        assertFalse(none.all)
        assertEquals(emptyList<WatchItem>(), none.enabled)
    }

    @Test
    fun `ids in ENABLED without an EMU_ line are kept as unknown`() {
        val list = WatchListParser.parse("ENABLED=a,citron\nEMU_a=\"com.a|-|-\"\n#EMU_citron=\"org.citron|-|-\"\n", spec)
        assertEquals(listOf("a"), list.enabled.map { it.id })
        assertEquals(listOf("citron"), list.unknown)
        assertTrue(list.isEnabled("citron"))
    }

    @Test
    fun `a spec where empty means none`() {
        val strict = WatchListSpec(enabledKey = "ON", itemPrefix = "APP_", emptyMeansAll = false)
        val list = WatchListParser.parse("ON=\nAPP_x=\"com.x\"\n", strict)
        assertFalse(list.all)
        assertEquals(listOf(WatchItem("x", "com.x")), list.items)
        assertEquals(emptyList<WatchItem>(), list.enabled)
    }

    @Test
    fun `withEnabled changes only the ENABLED line of the example, byte for byte`() {
        val before = example()
        val after = WatchListParser.withEnabled(before, spec, listOf("retroarch", "ppsspp", "bad id", "retroarch"))
        val beforeLines = before.split('\n')
        val afterLines = after.split('\n')
        assertEquals(beforeLines.size, afterLines.size)
        val changed = beforeLines.indices.filter { beforeLines[it] != afterLines[it] }
        assertEquals(listOf(beforeLines.indexOfFirst { it.startsWith("ENABLED=") }), changed)
        assertEquals("ENABLED=retroarch,ppsspp", afterLines[changed.single()])
        val reread = WatchListParser.parse(after, spec)
        assertEquals(listOf("retroarch", "ppsspp"), reread.enabled.map { it.id })
        assertEquals(WatchListParser.parse(before, spec).items, reread.items)
    }

    @Test
    fun `withEnabled with every id writes them all by name`() {
        val after = WatchListParser.withEnabled(example(), spec, EXAMPLE_IDS)
        assertEquals("ENABLED=${EXAMPLE_IDS.joinToString(",")}", after.lines().single { it.startsWith("ENABLED=") })
        assertFalse(WatchListParser.parse(after, spec).all)
    }

    private fun example(): String =
        requireNotNull(javaClass.classLoader?.getResource("savescript/savescript.conf.example")) { "missing example" }.readText()

    private companion object {
        val EXAMPLE_IDS = listOf(
            "retroarch", "ppsspp", "ppssppduo", "ppsspp_free", "dolphin", "duckstation", "aethersx2", "azahar",
            "azaharplus", "lime3ds", "melonds", "eden", "eden_nightly",
        )
    }
}
