package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * AynRamScript 9.4's lock makes the version folder read-only but leaves dropcache.conf writable, so ThorSM can't create
 * its temporary file next to it and must write the settings file in place.
 */
class LockedFolderWriteTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var folders: VersionFolders
    private lateinit var dir: File
    private val conf get() = File(dir, CONF)
    private val notify = requireNotNull(AynRamScriptProfile.notification)
    private val plusZone = requireNotNull(AynRamScriptProfile.config).keys.first { it.key == "PLUS_ZONE" }

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { download }
        dir = folders.folder(VERSION).apply { mkdirs() }
        conf.writeText("APPS=a.b\n")
        dir.setWritable(false, false)
        // Root ignores folder modes, so there is nothing to test there.
        assumeFalse(runCatching { File(dir, PROBE).createNewFile() }.getOrDefault(false))
    }

    @After
    fun tearDown() {
        dir.setWritable(true, false)
    }

    @Test
    fun `a switch saves in place when the folder is read-only`() = runBlocking {
        assertTrue(folders.writeSwitch(VERSION, notify, on = false).isSuccess)
        assertFalse(ConfEditor.isOn(conf.readText(), notify))
        assertEquals(listOf(CONF), dir.list()?.toList())
    }

    @Test
    fun `a setting saves in place when the folder is read-only`() = runBlocking {
        assertTrue(folders.writeConfKey(VERSION, plusZone, "movable").isSuccess)
        assertEquals("APPS=a.b\nPLUS_ZONE=movable\n", conf.readText())
        assertEquals(listOf(CONF), dir.list()?.toList())
    }

    @Test
    fun `a settings file that is read-only too still fails`() = runBlocking {
        conf.setWritable(false, false)
        assertTrue(folders.writeConfKey(VERSION, plusZone, "movable").isFailure)
        assertEquals("APPS=a.b\n", conf.readText())
    }

    private companion object {
        const val VERSION = "9.4-16gb"
        const val CONF = "dropcache.conf"
        const val PROBE = "probe"
    }
}
