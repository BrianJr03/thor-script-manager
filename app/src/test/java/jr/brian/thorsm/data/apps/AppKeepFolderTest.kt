package jr.brian.thorsm.data.apps

import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** `APP_KEEP=` in a version folder: read from its settings file (else the default), written to it. */
class AppKeepFolderTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val example = "DEST=/sdcard/SaveBackups\n\n# How many backups to keep per app.\nAPP_KEEP=3\n\nINTERVAL=30\n"
    private lateinit var folders: VersionFolders
    private lateinit var dir: File
    private val conf get() = File(dir, "savescript.conf")

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, SaveScriptProfile) { download }
        dir = folders.folder(VERSION).apply { mkdirs() }
    }

    @Test
    fun `only a version with app backups has the setting`() = runBlocking {
        File(dir, "savescript.conf.example").writeText("DEST=/sdcard/SaveBackups\n")
        assertNull(folders.appKeep(VERSION))
        File(dir, "savescript.conf.example").writeText(example)
        assertEquals(3, folders.appKeep(VERSION))
        val aynFolders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { tmp.root }
        assertNull(aynFolders.appKeep(VERSION))
        assertTrue(aynFolders.writeAppKeep(VERSION, 3).isFailure)
    }

    @Test
    fun `writing starts the settings file from the example and changes only that line`() = runBlocking {
        File(dir, "savescript.conf.example").writeText(example)
        folders.writeAppKeep(VERSION, 5).getOrThrow()
        assertEquals(example.replace("APP_KEEP=3", "APP_KEEP=5"), conf.readText())
        assertEquals(5, folders.appKeep(VERSION))
        conf.writeText("ENABLED=dolphin\n")
        assertEquals(3, folders.appKeep(VERSION))
        folders.writeAppKeep(VERSION, 10).getOrThrow()
        assertEquals("ENABLED=dolphin\nAPP_KEEP=10\n", conf.readText())
    }

    private companion object {
        const val VERSION = "v0.1.8"
    }
}
