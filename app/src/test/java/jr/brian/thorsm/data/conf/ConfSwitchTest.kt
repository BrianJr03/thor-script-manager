package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.FolderHashes
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** AynRamScript 8.8's notification setting: `NOTIFY=off` in dropcache.conf, on without it. */
class ConfSwitchTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val notify = requireNotNull(AynRamScriptProfile.notification)
    private val example = """
        # The notification while the script runs: on (the default) or off. Tap it to open the
        # menu, swipe it away to close the script completely.
        #NOTIFY=off

        #HIGH_MB=2560
    """.trimIndent() + "\n"

    @Test
    fun `on by default, off only when the line the script reads says off`() {
        assertTrue(ConfEditor.isOn(null, notify))
        assertTrue(ConfEditor.isOn(example, notify))
        assertFalse(ConfEditor.isOn("NOTIFY=off\n", notify))
        assertFalse(ConfEditor.isOn("NOTIFY = off # quiet\n", notify))
        assertTrue(ConfEditor.isOn("NOTIFY=off\nNOTIFY=on\n", notify))
        assertTrue(ConfEditor.isOn("NOTIFY=on\n", notify))
    }

    @Test
    fun `turning it off fills the example's commented line and keeps everything else`() {
        val off = ConfEditor.withSwitch(example, notify, on = false)
        assertEquals(example.replace("#NOTIFY=off", "NOTIFY=off"), off)
        assertFalse(ConfEditor.isOn(off, notify))
    }

    @Test
    fun `off then on again gives the example back as it was`() {
        val off = ConfEditor.withSwitch(example, notify, on = false)
        assertEquals(example, ConfEditor.withSwitch(off, notify, on = true))
    }

    @Test
    fun `turning it back on comments the line out and keeps the other lines`() {
        val conf = "APPS=a.b\n# keep me\nHIGH_MB=2000\n"
        val off = ConfEditor.withSwitch(conf, notify, on = false)
        assertEquals("APPS=a.b\n# keep me\nHIGH_MB=2000\nNOTIFY=off\n", off)
        val on = ConfEditor.withSwitch(off, notify, on = true)
        assertEquals("APPS=a.b\n# keep me\nHIGH_MB=2000\n#NOTIFY=off\n", on)
        assertTrue(ConfEditor.isOn(on, notify))
        assertEquals(on, ConfEditor.withSwitch(on, notify, on = true))
    }

    @Test
    fun `turning it off twice writes one line`() {
        val once = ConfEditor.withSwitch("APPS=a.b\n", notify, on = false)
        assertEquals(once, ConfEditor.withSwitch(once, notify, on = false))
        assertEquals(1, once.lines().count { it.startsWith("NOTIFY") })
    }

    @Test
    fun `an existing on line becomes off instead of adding another`() {
        assertEquals("NOTIFY=off\nAPPS=a.b\n", ConfEditor.withSwitch("NOTIFY=on\nAPPS=a.b\n", notify, on = false))
    }

    @Test
    fun `turning it on removes every active line, keeping an existing comment and line endings`() {
        val conf = "NOTIFY=off\r\n#NOTIFY=off\r\nAPPS=a.b\r\n  NOTIFY = off\r\nNOTIFY_X=1\r\n"
        assertEquals("#NOTIFY=off\r\nAPPS=a.b\r\nNOTIFY_X=1\r\n", ConfEditor.withSwitch(conf, notify, on = true))
    }

    @Test
    fun `a file with no NOTIFY line is unchanged when turned on`() {
        assertEquals(example, ConfEditor.withSwitch(example, notify, on = true))
    }

    private lateinit var folders: VersionFolders
    private lateinit var dir: File

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { download }
        dir = folders.folder(VERSION).apply { mkdirs() }
        File(dir, "dropcache.conf.example").writeText(example)
    }

    private val conf get() = File(dir, "dropcache.conf")

    @Test
    fun `only a version whose body sets NOTIFY knows the setting`() = runBlocking {
        File(dir, "dropcache_body.sh").writeText("VERSION=8.7\n")
        assertFalse(folders.knows(VERSION, notify))
        File(dir, "dropcache_body.sh").writeText("VERSION=8.8\n# The notification\nNOTIFY=on\n")
        assertTrue(folders.knows(VERSION, notify))
    }

    @Test
    fun `turning it off without a settings file starts one from the example`() = runBlocking {
        folders.writeSwitch(VERSION, notify, on = false).getOrThrow()
        assertEquals(example.replace("#NOTIFY=off", "NOTIFY=off"), conf.readText())
        assertFalse(folders.switchOn(VERSION, notify))
        assertFalse(File(dir, VersionFolders.tempName("dropcache.conf")).exists())
    }

    @Test
    fun `turning it on without a settings file writes nothing`() = runBlocking {
        folders.writeSwitch(VERSION, notify, on = true).getOrThrow()
        assertFalse(conf.exists())
        assertTrue(folders.switchOn(VERSION, notify))
    }

    @Test
    fun `the round trip in a settings file keeps the apps line`() = runBlocking {
        conf.writeText("APPS=com.droiddeck.launcher\nAUTOSTART=on\n")
        folders.writeSwitch(VERSION, notify, on = false).getOrThrow()
        assertEquals("APPS=com.droiddeck.launcher\nAUTOSTART=on\nNOTIFY=off\n", conf.readText())
        folders.writeSwitch(VERSION, notify, on = true).getOrThrow()
        assertEquals("APPS=com.droiddeck.launcher\nAUTOSTART=on\n#NOTIFY=off\n", conf.readText())
        assertTrue(folders.switchOn(VERSION, notify))
        assertEquals(listOf("com.droiddeck.launcher"), folders.watchedApps(VERSION))
    }

    @Test
    fun `the settings file and its temporary copy are left out of the trust check`() {
        val excluded = FolderHashes.excludedNames(AynRamScriptProfile)
        assertTrue("dropcache.conf" in excluded)
        assertTrue(VersionFolders.tempName("dropcache.conf") in excluded)
    }

    private companion object {
        const val VERSION = "8.8-auto"
    }
}
