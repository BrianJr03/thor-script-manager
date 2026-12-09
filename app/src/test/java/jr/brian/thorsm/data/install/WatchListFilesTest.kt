package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** SaveScript's savescript.conf in a version folder: read with the script's fallback, written one line at a time. */
class WatchListFilesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var folders: VersionFolders
    private lateinit var dir: File
    private val conf get() = File(dir, CONF)
    private val example get() = File(dir, EXAMPLE)

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, SaveScriptProfile) { download }
        dir = folders.folder(VERSION).apply { mkdirs() }
    }

    @Test
    fun `without savescript_conf the example is read, as the script does`() = runBlocking<Unit> {
        example.writeText(exampleText())
        val list = requireNotNull(folders.watchList(VERSION))
        assertEquals(13, list.items.size)
        assertEquals(13, list.enabled.size)
        conf.writeText("ENABLED=dolphin\nEMU_dolphin=\"org.dolphinemu.dolphinemu|-|-\"\n")
        // The script reads only savescript.conf once it exists, so its two lines are the whole list.
        val own = requireNotNull(folders.watchList(VERSION))
        assertEquals(listOf("dolphin"), own.items.map { it.id })
    }

    @Test
    fun `a folder with neither file has no list`() = runBlocking<Unit> {
        assertNull(folders.watchList(VERSION))
    }

    @Test
    fun `saving creates savescript_conf from the example, changing only ENABLED`() = runBlocking<Unit> {
        val original = exampleText()
        example.writeText(original)
        assertTrue(folders.writeWatchList(VERSION, listOf("retroarch", "dolphin")).isSuccess)
        // The example is never touched.
        assertEquals(original, example.readText())
        assertEquals(original.replaceEnabled("ENABLED=retroarch,dolphin"), conf.readText())
        assertEquals(listOf("retroarch", "dolphin"), requireNotNull(folders.watchList(VERSION)).enabled.map { it.id })
        assertEquals(listOf(CONF, EXAMPLE), dir.list()?.sorted())
    }

    @Test
    fun `saving an existing savescript_conf keeps every other byte, CRLF included`() = runBlocking<Unit> {
        val mine = exampleText().replace("KEEP=10", "KEEP=25").replace("\n", "\r\n") +
            "# my own emulator\r\nEMU_myemu=\"org.my.emu|/data/media/0/MyEmu|-\"\r\n"
        conf.writeText(mine)
        example.writeText(exampleText())
        assertTrue(folders.writeWatchList(VERSION, listOf("myemu", "ppsspp")).isSuccess)
        val expected = mine.replaceEnabled("ENABLED=myemu,ppsspp", lineEnd = "\r\n")
        assertEquals(expected, conf.readText())
        assertEquals(listOf(CONF, EXAMPLE), dir.list()?.sorted())
    }

    @Test
    fun `a save moves the modified time on, so the watcher sees a change of the same size`() = runBlocking<Unit> {
        conf.writeText(exampleText())
        val old = System.currentTimeMillis() - HOUR_MS
        assertTrue(conf.setLastModified(old))
        val before = System.currentTimeMillis()
        // azahar for ppsspp: the same length, so only the time tells the watcher.
        val all = requireNotNull(folders.watchList(VERSION)).items.map { it.id }
        assertTrue(folders.writeWatchList(VERSION, all - "azahar").isSuccess)
        val size = conf.length()
        assertTrue(folders.writeWatchList(VERSION, all - "ppsspp").isSuccess)
        assertEquals(size, conf.length())
        assertTrue("${conf.lastModified()} < $before", conf.lastModified() >= before - FS_TIME_SLACK_MS)
    }

    @Test
    fun `saving without either file fails and writes nothing`() = runBlocking<Unit> {
        assertTrue(folders.writeWatchList(VERSION, listOf("retroarch")).isFailure)
        assertFalse(conf.exists())
    }

    @Test
    fun `an empty choice is refused, since the script reads it as every emulator`() = runBlocking<Unit> {
        example.writeText(exampleText())
        assertTrue(folders.writeWatchList(VERSION, emptyList()).isFailure)
        assertFalse(conf.exists())
    }

    @Test
    fun `AynRamScript has no watch list and its dropcache_conf is left alone`() = runBlocking<Unit> {
        val download = tmp.newFolder("AynDownload")
        val ayn = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { download }
        val aynDir = ayn.folder("8.6-auto").apply { mkdirs() }
        val dropcache = File(aynDir, "dropcache.conf").apply { writeText("APPS=com.droiddeck.launcher\nENABLED=x\n") }
        assertNull(ayn.watchList("8.6-auto"))
        assertTrue(ayn.writeWatchList("8.6-auto", listOf("x")).isFailure)
        assertEquals("APPS=com.droiddeck.launcher\nENABLED=x\n", dropcache.readText())
        assertEquals(listOf("com.droiddeck.launcher"), ayn.watchedApps("8.6-auto"))
    }

    private fun exampleText(): String =
        requireNotNull(javaClass.classLoader?.getResource("savescript/$EXAMPLE")) { "missing example" }.readText()

    /** [this] with its one `ENABLED=` line replaced by [line]. */
    private fun String.replaceEnabled(line: String, lineEnd: String = "\n"): String {
        val lines = split(lineEnd)
        val index = lines.indexOfFirst { it.startsWith("ENABLED=") }
        assertTrue(index >= 0)
        return lines.toMutableList().apply { this[index] = line }.joinToString(lineEnd)
    }

    private companion object {
        const val VERSION = "v0.1.2"
        const val CONF = "savescript.conf"
        const val EXAMPLE = "savescript.conf.example"
        const val HOUR_MS = 3_600_000L

        /** File systems keep the time in whole seconds or coarser. */
        const val FS_TIME_SLACK_MS = 2_000L
    }
}
