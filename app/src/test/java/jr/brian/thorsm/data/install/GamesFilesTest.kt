package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.games.GamesConf
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** SaveScript's `GAMES_<id>` lines in a version folder's savescript.conf, written one line at a time. */
class GamesFilesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var folders: VersionFolders
    private lateinit var dir: File
    private val spec = requireNotNull(SaveScriptProfile.games)
    private val conf get() = File(dir, CONF)
    private val example get() = File(dir, EXAMPLE)

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, SaveScriptProfile) { download }
        dir = folders.folder(VERSION).apply { mkdirs() }
    }

    @Test
    fun `the first save makes savescript_conf from the example with only the games line added`() = runBlocking<Unit> {
        val original = exampleText()
        example.writeText(original)
        assertNull(GamesConf.chosen(requireNotNull(folders.settingsText(VERSION)), spec, "retroarch"))
        assertTrue(folders.writeGames(VERSION, "retroarch", listOf("_shared", "Pokemon Emerald (USA)"), setOf("_shared")).isSuccess)
        assertEquals(original, example.readText())
        assertEquals(original + "GAMES_retroarch=\"_shared|Pokemon Emerald (USA)\"\n", conf.readText())
        assertEquals(listOf("_shared", "Pokemon Emerald (USA)"), GamesConf.chosen(conf.readText(), spec, "retroarch"))
        assertEquals(listOf(CONF, EXAMPLE), dir.list()?.sorted())
    }

    @Test
    fun `saving keeps every other byte, CRLF included, and the same choice twice writes the same file`() = runBlocking<Unit> {
        val mine = exampleText().replace("KEEP=10", "KEEP=25").replace("\n", "\r\n") +
            "GAMES_ppsspp=\"ULUS10041DATA00|ULJM05500GAME\" # my PSP games\r\n" +
            "# my own emulator\r\nEMU_myemu=\"org.my.emu|/data/media/0/MyEmu|-\"\r\n"
        conf.writeText(mine)
        val listed = setOf("ULUS10041DATA00", "NPUH10091")
        assertTrue(folders.writeGames(VERSION, "ppsspp", listOf("NPUH10091", "ULUS10041DATA00"), listed).isSuccess)
        val expected = mine.replace(
            "GAMES_ppsspp=\"ULUS10041DATA00|ULJM05500GAME\" # my PSP games",
            "GAMES_ppsspp=\"ULUS10041DATA00|ULJM05500GAME|NPUH10091\" # my PSP games",
        )
        assertEquals(expected, conf.readText())
        val bytes = conf.readBytes()
        assertTrue(folders.writeGames(VERSION, "ppsspp", listOf("ULUS10041DATA00", "NPUH10091"), listed).isSuccess)
        assertArrayEquals(bytes, conf.readBytes())
        assertEquals(listOf(CONF), dir.list()?.toList())
    }

    @Test
    fun `a save moves the modified time on, so the watcher sees it`() = runBlocking<Unit> {
        conf.writeText("GAMES_eden=\"0100F2C0115B6000\"\n")
        assertTrue(conf.setLastModified(System.currentTimeMillis() - HOUR_MS))
        val before = System.currentTimeMillis()
        // A key of the same length: only the time tells the watcher.
        assertTrue(folders.writeGames(VERSION, "eden", listOf("0100F2C0115B7000"), setOf("0100F2C0115B6000", "0100F2C0115B7000")).isSuccess)
        assertTrue("${conf.lastModified()} < $before", conf.lastModified() >= before - FS_TIME_SLACK_MS)
    }

    @Test
    fun `an empty choice is refused and nothing is written`() = runBlocking<Unit> {
        example.writeText(exampleText())
        assertTrue(folders.writeGames(VERSION, "retroarch", emptyList(), setOf("_shared")).isFailure)
        assertFalse(conf.exists())
        conf.writeText("GAMES_retroarch=\"a\"\n")
        assertTrue(folders.writeGames(VERSION, "retroarch", emptyList(), setOf("a")).isFailure)
        assertEquals("GAMES_retroarch=\"a\"\n", conf.readText())
    }

    @Test
    fun `without either file nothing is written`() = runBlocking<Unit> {
        assertTrue(folders.writeGames(VERSION, "retroarch", listOf("a"), emptySet()).isFailure)
        assertFalse(conf.exists())
        assertNull(folders.settingsText(VERSION))
    }

    @Test
    fun `the settings the script reads are savescript_conf, else the example`() = runBlocking<Unit> {
        example.writeText("GAMES_eden=\"from example\"\n")
        assertEquals(listOf("from example"), GamesConf.chosen(requireNotNull(folders.settingsText(VERSION)), spec, "eden"))
        conf.writeText("KEEP=10\n")
        assertNull(GamesConf.chosen(requireNotNull(folders.settingsText(VERSION)), spec, "eden"))
    }

    @Test
    fun `AynRamScript has no games choice`() = runBlocking<Unit> {
        val download = tmp.newFolder("AynDownload")
        val ayn = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { download }
        val aynDir = ayn.folder("8.6-auto").apply { mkdirs() }
        val dropcache = File(aynDir, "dropcache.conf").apply { writeText("APPS=com.droiddeck.launcher\n") }
        assertTrue(ayn.writeGames("8.6-auto", "retroarch", listOf("a"), emptySet()).isFailure)
        assertEquals("APPS=com.droiddeck.launcher\n", dropcache.readText())
    }

    private fun exampleText(): String =
        requireNotNull(javaClass.classLoader?.getResource("savescript/$EXAMPLE")) { "missing example" }.readText()

    private companion object {
        const val VERSION = "v0.2.0"
        const val CONF = "savescript.conf"
        const val EXAMPLE = "savescript.conf.example"
        const val HOUR_MS = 3_600_000L

        /** File systems keep the time in whole seconds or coarser. */
        const val FS_TIME_SLACK_MS = 2_000L
    }
}
