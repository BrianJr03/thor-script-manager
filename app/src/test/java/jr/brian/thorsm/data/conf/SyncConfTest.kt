package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.games.GamesConf
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.SaveScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Save sync lines in savescript.conf: `SYNC_<id>="bananative=<key>|asterwake=<key>"` and `SYNC=0`. */
class SyncConfTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val spec = requireNotNull(SaveScriptProfile.sync)
    private val games = requireNotNull(SaveScriptProfile.games)
    private val watch = requireNotNull(SaveScriptProfile.watchList)
    private val mkw = "0400C3F00006E000"
    private val members = listOf(SyncLink("bananative", mkw), SyncLink("asterwake", mkw))
    private val version = "v0.1.11"

    private val conf = """
        # SaveScript settings
        ENABLED=retroarch,bananative
        GAMES_bananative="$mkw|0100A3D008C5C000"
        KEEP=10
        CUSTOM_THING=hello # kept
        EMU_bananative="dev.bananative.android|@nxnative_saves|-"
        EMU_asterwake="dev.asterwake.android|@nxnative_saves|-"

    """.trimIndent()

    @Test
    fun `linking writes the group, adds the key to both games lines and turns asterwake on`() {
        val linked = SyncConf.withGroup(conf, spec, games, watch, "g1", members)

        assertTrue(linked.contains("SYNC_g1=\"bananative=$mkw|asterwake=$mkw\""))
        // GAMES_asterwake was unset: it's made with just this game. GAMES_bananative keeps its other game.
        assertEquals(listOf(mkw), GamesConf.chosen(linked, games, "asterwake"))
        assertEquals(listOf(mkw, "0100A3D008C5C000"), GamesConf.chosen(linked, games, "bananative"))
        assertEquals("retroarch,bananative,asterwake", ConfEditor.value(linked, "ENABLED"))
        // Every line it doesn't own is left as it was.
        assertTrue(linked.contains("CUSTOM_THING=hello # kept"))
        assertTrue(linked.contains("KEEP=10"))
        assertTrue(linked.startsWith("# SaveScript settings\n"))
    }

    @Test
    fun `linking round trips through read`() {
        val read = SyncConf.read(SyncConf.withGroup(conf, spec, games, watch, "g1", members), spec)

        assertTrue(read.enabled)
        assertEquals(listOf(SyncGroupLine("g1", members)), read.groups)
        assertEquals(mkw, read.groups.single().key)
        assertEquals("g1", read.groupOf("asterwake", mkw)?.id)
    }

    @Test
    fun `linking with an empty enabled line keeps every emulator on`() {
        val all = conf.replace("ENABLED=retroarch,bananative", "ENABLED=")
        val linked = SyncConf.withGroup(all, spec, games, watch, "g1", members)
        // Every app is watched already, so the line stays empty.
        assertEquals("", ConfEditor.value(linked, "ENABLED"))
    }

    @Test
    fun `linking again leaves games lines that already hold the key`() {
        val once = SyncConf.withGroup(conf, spec, games, watch, "g1", members)
        val twice = SyncConf.withGroup(once, spec, games, watch, "g1", members)
        assertEquals(once, twice)
    }

    @Test
    fun `a group SaveScript would skip is refused`() {
        val outsider = listOf(SyncLink("bananative", mkw), SyncLink("retroarch", mkw))
        assertThrows(IllegalArgumentException::class.java) { SyncConf.withGroup(conf, spec, games, watch, "g1", outsider) }
        assertThrows(IllegalArgumentException::class.java) { SyncConf.withGroup(conf, spec, games, watch, "G1", members) }
        assertThrows(IllegalArgumentException::class.java) { SyncConf.withGroup(conf, spec, games, watch, "g1", members.take(1)) }
    }

    @Test
    fun `bad lines are skipped, unknown keys and other SYNC_ settings are ignored`() {
        val text = """
            SYNC_g1="bananative=$mkw|asterwake=$mkw"
            SYNC_g2="bananative=$mkw"
            SYNC_g3="bananative=$mkw|retroarch=$mkw"
            SYNC_g4="bananative=$mkw|bananative=$mkw"
            SYNC_g5=nonsense
            SYNC_KEEP_DAYS=7
            #SYNC_g9="bananative=0100000000000000|asterwake=0100000000000000"
            SYNC_UNKNOWN_KEY=1
        """.trimIndent()

        val read = SyncConf.read(text, spec)

        assertEquals(listOf("g1"), read.groups.map { it.id })
        assertEquals(listOf("g2", "g3", "g4", "g5"), read.skipped.map { it.id })
        // The commented example line is neither a group nor reused as an id.
        assertEquals("g2", SyncConf.nextId("SYNC_g1=\"x\"\n#SYNC_g3=\"y\"", spec))
        assertEquals("g10", SyncConf.nextId((1..9).joinToString("\n") { "#SYNC_g$it=x" }, spec))
    }

    @Test
    fun `the last line for an id wins, like conf_get`() {
        val other = "0100A3D008C5C000"
        val text = "SYNC_g1=\"bananative=$mkw|asterwake=$mkw\"\nSYNC_g1='bananative=$other|asterwake=$other'\n"
        assertEquals(other, SyncConf.read(text, spec).groups.single().key)
    }

    @Test
    fun `SYNC=0 turns every link off`() {
        assertFalse(SyncConf.read("SYNC=0\n", spec).enabled)
        assertTrue(SyncConf.read("SYNC=1\n", spec).enabled)
        assertTrue(SyncConf.read("", spec).enabled)
    }

    @Test
    fun `pausing keeps the line for ThorSM and hides it from SaveScript, resuming puts it back`() {
        val linked = SyncConf.withGroup(conf, spec, games, watch, "g1", members)
        val paused = SyncConf.withPaused(linked, spec, "g1", paused = true)

        assertNull(ConfEditor.value(paused, "SYNC_g1"))
        assertEquals(listOf(SyncGroupLine("g1", members, paused = true)), SyncConf.read(paused, spec).groups)
        assertEquals(linked, SyncConf.withPaused(paused, spec, "g1", paused = false))
        // Nothing to do: the same text.
        assertEquals(linked, SyncConf.withPaused(linked, spec, "g1", paused = false))
    }

    @Test
    fun `unlinking removes only the group line, never the games or enabled lines`() {
        val linked = SyncConf.withGroup(conf, spec, games, watch, "g1", members)
        val unlinked = SyncConf.withoutGroup(linked, spec, "g1")

        assertTrue(SyncConf.read(unlinked, spec).groups.isEmpty())
        assertEquals(listOf(mkw), GamesConf.chosen(unlinked, games, "asterwake"))
        assertEquals(ConfEditor.value(linked, "ENABLED"), ConfEditor.value(unlinked, "ENABLED"))
        assertTrue(SyncConf.read(SyncConf.withoutGroup(SyncConf.withPaused(linked, spec, "g1", true), spec, "g1"), spec).groups.isEmpty())
    }

    @Test
    fun `CRLF settings keep their line endings and every other line through link, pause, resume and unlink`() {
        val crlf = conf.replace("\n", "\r\n")
        val linked = SyncConf.withGroup(crlf, spec, games, watch, "g1", members)
        val paused = SyncConf.withPaused(linked, spec, "g1", paused = true)
        val resumed = SyncConf.withPaused(paused, spec, "g1", paused = false)
        val unlinked = SyncConf.withoutGroup(resumed, spec, "g1")

        listOf(linked, paused, resumed, unlinked).forEach { text ->
            // Every line break is still CRLF, and the lines the user had are all there.
            assertFalse(Regex("[^\r]\n").containsMatchIn(text))
            assertTrue(text.contains("CUSTOM_THING=hello # kept\r\n"))
            assertTrue(text.contains("KEEP=10\r\n"))
        }
        assertEquals(members, SyncConf.read(resumed, spec).group("g1")?.members)
        assertEquals(linked, resumed)
        assertTrue(SyncConf.read(unlinked, spec).groups.isEmpty())
    }

    @Test
    fun `a trailing comment on a group line survives pause and resume`() {
        val text = "KEEP=10\nSYNC_g1=\"bananative=$mkw|asterwake=$mkw\" # Mario Kart\n"
        val paused = SyncConf.withPaused(text, spec, "g1", paused = true)
        assertEquals("KEEP=10\n#paused SYNC_g1=\"bananative=$mkw|asterwake=$mkw\" # Mario Kart\n", paused)
        assertEquals(listOf(SyncGroupLine("g1", members, paused = true)), SyncConf.read(paused, spec).groups)
        assertEquals(text, SyncConf.withPaused(paused, spec, "g1", paused = false))
    }

    @Test
    fun `with two paused lines for an id the last one is read and resumed`() {
        val other = "0100A3D008C5C000"
        val text = "#paused SYNC_g1=\"bananative=$mkw|asterwake=$mkw\"\nKEEP=10\n#paused SYNC_g1=\"bananative=$other|asterwake=$other\"\n"
        assertEquals(other, SyncConf.read(text, spec).groups.single().key)
        val resumed = SyncConf.withPaused(text, spec, "g1", paused = false)
        assertEquals("KEEP=10\nSYNC_g1=\"bananative=$other|asterwake=$other\"\n", resumed)
    }

    @Test
    fun `linking a version with only the example starts its settings file from it`() = runBlocking {
        val download = tmp.newFolder("Download")
        val folders = VersionFolders(Dispatchers.Unconfined, SaveScriptProfile) { download }
        val dir = folders.folder(version).apply { mkdirs() }
        val example = "# example\nSYNC=1\n$conf"
        File(dir, "savescript.conf.example").writeText(example)

        assertTrue(folders.writeSettings(version) { SyncConf.withGroup(it, spec, games, watch, "g1", members) }.isSuccess)

        val written = File(dir, "savescript.conf").readText()
        assertTrue(written.startsWith("# example\nSYNC=1\n"))
        assertEquals(members, SyncConf.read(written, spec).group("g1")?.members)
        assertEquals(listOf(mkw), GamesConf.chosen(written, games, "asterwake"))
        // The example itself is left as it shipped.
        assertEquals(example, File(dir, "savescript.conf.example").readText())
    }

    @Test
    fun `a version knows sync when its settings or example mention it`() {
        assertTrue(SyncConf.supported(null, "# Save sync\nSYNC=1\n", "0.1.12", spec))
        assertTrue(SyncConf.supported("#SYNC=1\n", null, "0.1.12", spec))
        assertTrue(SyncConf.supported("KEEP=10\n", "#SYNC_g1=\"bananative=x|asterwake=x\"\n", "0.1.12", spec))
        assertFalse(SyncConf.supported("KEEP=10\n", "ENABLED=\n", "0.1.12", spec))
        assertFalse(SyncConf.supported(null, null, "0.1.12", spec))
    }

    @Test
    fun `linking needs a version whose copy keeps the other app's folders`() {
        val conf = "SYNC=1\n"
        assertFalse(SyncConf.supported(conf, null, "0.1.11", spec))
        assertFalse(SyncConf.supported(conf, null, null, spec))
        assertTrue(SyncConf.supported(conf, null, "0.1.12", spec))
        assertTrue(SyncConf.supported(conf, null, "0.2.0", spec))
    }
}
