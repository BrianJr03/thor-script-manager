package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.install.VersionFolders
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

/** SaveScript's PC backup settings: `PC_MAX_MB=` (MB, default 50) and `PC_STEAM_CLOUD=backup|skip` (default backup). */
class PcBackupConfTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val spec = requireNotNull(SaveScriptProfile.pcBackup)
    private val example = """
        # Most MB of saves one PC game may have to be backed up.
        PC_MAX_MB=50

        # backup or skip games that have Steam Cloud.
        PC_STEAM_CLOUD=backup

        ENABLED=retroarch
    """.trimIndent() + "\n"

    @Test
    fun `the defaults apply without a file or a valid line`() {
        val defaults = PcBackupValues(sizeMb = 50, steamCloud = true)
        assertEquals(defaults, PcBackupConf.read(null, spec))
        assertEquals(defaults, PcBackupConf.read("ENABLED=retroarch\n", spec))
        assertEquals(defaults, PcBackupConf.read("PC_MAX_MB=lots\nPC_STEAM_CLOUD=maybe\n", spec))
        assertEquals(defaults, PcBackupConf.read("PC_MAX_MB=-5\n", spec))
    }

    @Test
    fun `reads the line the script reads`() {
        assertEquals(PcBackupValues(100, false), PcBackupConf.read("PC_MAX_MB=100\nPC_STEAM_CLOUD=skip\n", spec))
        assertEquals(PcBackupValues(20, true), PcBackupConf.read("PC_MAX_MB=10\nPC_MAX_MB = \"20\" # later wins\n", spec))
        assertEquals(PcBackupValues(50, true), PcBackupConf.read("#PC_STEAM_CLOUD=skip\n", spec))
        // 0 is SaveScript's "no limit", set by hand; it shows as its own choice.
        assertEquals(PcBackupValues(PcBackupValues.NO_LIMIT, true), PcBackupConf.read("PC_MAX_MB=0\n", spec))
    }

    @Test
    fun `writing one setting changes only its line`() {
        val sized = PcBackupConf.withSizeMb(example, spec, 200)
        assertEquals(example.replace("PC_MAX_MB=50", "PC_MAX_MB=200"), sized)
        val skipped = PcBackupConf.withSteamCloud(sized, spec, backup = false)
        assertEquals(sized.replace("PC_STEAM_CLOUD=backup", "PC_STEAM_CLOUD=skip"), skipped)
        assertEquals(PcBackupValues(200, false), PcBackupConf.read(skipped, spec))
        assertEquals(sized, PcBackupConf.withSteamCloud(skipped, spec, backup = true))
    }

    @Test
    fun `a file without the lines gets them added`() {
        val conf = PcBackupConf.withSteamCloud(PcBackupConf.withSizeMb("ENABLED=dolphin\n", spec, 10), spec, backup = false)
        assertEquals("ENABLED=dolphin\nPC_MAX_MB=10\nPC_STEAM_CLOUD=skip\n", conf)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a size of zero is refused`() {
        PcBackupConf.withSizeMb(example, spec, 0)
    }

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
    fun `only a version whose example has the size line knows the settings`() = runBlocking {
        File(dir, "savescript.conf.example").writeText("ENABLED=retroarch\n")
        assertNull(folders.pcBackup(VERSION))
        File(dir, "savescript.conf.example").writeText(example)
        assertEquals(PcBackupValues(50, true), folders.pcBackup(VERSION))
    }

    @Test
    fun `a script without the settings has none`() = runBlocking {
        val aynFolders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { tmp.root }
        assertNull(aynFolders.pcBackup(VERSION))
        assertTrue(aynFolders.writePcSizeMb(VERSION, 50).isFailure)
    }

    @Test
    fun `writing without a settings file starts one from the example`() = runBlocking {
        File(dir, "savescript.conf.example").writeText(example)
        folders.writePcSizeMb(VERSION, 100).getOrThrow()
        assertEquals(example.replace("PC_MAX_MB=50", "PC_MAX_MB=100"), conf.readText())
        folders.writePcSteamCloud(VERSION, backup = false).getOrThrow()
        assertEquals(PcBackupValues(100, false), folders.pcBackup(VERSION))
        assertFalse(File(dir, VersionFolders.tempName("savescript.conf")).exists())
    }

    @Test
    fun `the settings file wins over the example once it exists`() = runBlocking {
        File(dir, "savescript.conf.example").writeText(example)
        conf.writeText("ENABLED=dolphin\nPC_STEAM_CLOUD=skip\n")
        assertEquals(PcBackupValues(50, false), folders.pcBackup(VERSION))
        folders.writePcSizeMb(VERSION, 20).getOrThrow()
        assertEquals("ENABLED=dolphin\nPC_STEAM_CLOUD=skip\nPC_MAX_MB=20\n", conf.readText())
    }

    private companion object {
        const val VERSION = "1.4.0"
    }
}
