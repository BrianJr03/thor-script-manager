package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.install.ZipInstall
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A version folder's record in app-private storage, against its files in Download. */
class VersionHashesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var download: File
    private lateinit var records: File
    private val unreadable = mutableListOf<File>()

    @Before
    fun setUp() {
        download = tmp.newFolder("Download")
        records = tmp.newFolder("files", "script_hashes", "savescript")
    }

    private fun hashes(profile: ScriptProfile = SaveScriptProfile): VersionHashes {
        val folders = VersionFolders(Dispatchers.Unconfined, profile) { download }
        return VersionHashes(folders, records, Dispatchers.Unconfined) { file, _ -> unreadable += file }
    }

    /** A hand-copied SaveScript folder: its scripts, launchers, example and the files it and the user write. */
    private fun savescriptFolder(name: String = VERSION): File =
        File(download, "SaveScript/$name").apply {
            mkdirs()
            File(this, "savescript_ctl.sh").writeText("VERSION=0.1.3\n")
            File(this, "savescript_run.sh").writeText("sh '/sdcard/Download/SaveScript/$name/savescript_ctl.sh' start\n")
            File(this, "savescript.conf.example").writeText("ENABLED=\n")
            File(this, "savescript.conf").writeText("ENABLED=dolphin\n")
            File(this, "savescript_status.txt").writeText("SAVESCRIPT\n")
        }

    @Test
    fun `a version with no record is unrecorded`() = runBlocking<Unit> {
        savescriptFolder()
        assertEquals(FolderCheck.Unrecorded, hashes().check(VERSION))
    }

    @Test
    fun `trusted files match until one changes, appears or goes missing`() = runBlocking<Unit> {
        val dir = savescriptFolder()
        val hashes = hashes()
        assertTrue(hashes.recordNow(VERSION).isSuccess)
        assertEquals(FolderCheck.Match, hashes.check(VERSION))

        File(dir, "zz_test.txt").writeText("test\n")
        assertEquals(FolderCheck.Changed(emptySet(), setOf("zz_test.txt"), emptySet()), hashes.check(VERSION))
        File(dir, "zz_test.txt").delete()
        assertEquals(FolderCheck.Match, hashes.check(VERSION))

        File(dir, "savescript_ctl.sh").appendText("reboot\n")
        assertEquals(FolderCheck.Changed(setOf("savescript_ctl.sh"), emptySet(), emptySet()), hashes.check(VERSION))

        File(dir, "savescript_ctl.sh").writeText("VERSION=0.1.3\n")
        File(dir, "savescript_run.sh").delete()
        assertEquals(FolderCheck.Changed(emptySet(), emptySet(), setOf("savescript_run.sh")), hashes.check(VERSION))
    }

    @Test
    fun `the settings and the files the script writes can change`() = runBlocking<Unit> {
        val dir = savescriptFolder()
        val hashes = hashes()
        hashes.recordNow(VERSION)
        File(dir, "savescript.conf").writeText("ENABLED=ppsspp\n")
        File(dir, "savescript_status.txt").writeText("SAVESCRIPT\nrunning\n")
        File(dir, "savescript_games.txt").writeText("GAMES\t1\t0.1.3\n")
        File(dir, "savescript_games.txt.tmp").writeText("GAMES")
        File(dir, "savescript_list.txt").writeText("")
        File(dir, "savescript_report.txt").writeText("report")
        File(dir, ".savescript.conf.tmp").writeText("ENABLED=")
        assertEquals(FolderCheck.Match, hashes.check(VERSION))
    }

    @Test
    fun `forgetting a deleted version's record makes it unrecorded again`() = runBlocking<Unit> {
        savescriptFolder()
        val hashes = hashes()
        hashes.recordNow(VERSION)
        hashes.forget(VERSION)
        assertEquals(FolderCheck.Unrecorded, hashes.check(VERSION))
    }

    @Test
    fun `a record is found in any case, as shared storage finds the folder`() = runBlocking<Unit> {
        savescriptFolder()
        val hashes = hashes()
        hashes.recordNow(VERSION)
        assertEquals(listOf("v0.1.3.sha256"), records.list()?.toList())
        assertEquals(FolderCheck.Match, hashes.check(VERSION))
    }

    @Test
    fun `a record that can't be read counts as unrecorded and is reported`() = runBlocking<Unit> {
        savescriptFolder()
        File(records, "v0.1.3.sha256").writeText("not a record\n")
        assertEquals(FolderCheck.Unrecorded, hashes().check(VERSION))
        assertEquals(listOf("v0.1.3.sha256"), unreadable.map { it.name })
    }

    @Test
    fun `an install records the files it copies, launchers rewritten, and keeps the user's settings out`() = runBlocking<Unit> {
        val zip = File(requireNotNull(javaClass.classLoader?.getResource("zips/AynRamScript-8.6-auto.zip")).toURI())
        val profile = AynRamScriptProfile
        val staging = tmp.newFolder("staging")
        ZipInstall.extract(zip, staging, profile)
        ZipInstall.rewriteLaunchers(staging, "/sdcard/Download/AynRamScript/8.6-auto/dropcache_ctl.sh", profile)
        val hashes = hashes(profile)
        val installed = hashes.hashesOf(staging)
        // A reinstall over a folder that already has the user's settings and the script's status.
        val target = File(download, "AynRamScript/8.6-auto").apply { mkdirs() }
        File(target, "dropcache.conf").writeText("APPS=com.example\n")
        File(target, "dropcache_status.txt").writeText("AYNRAMSCRIPT\n")
        ZipInstall.copyInto(staging, target, profile)
        hashes.write("8.6-auto", installed)

        assertEquals(staging.list()?.sorted(), installed.keys.toList())
        assertEquals(FolderHashes.sha256(File(staging, "dropcache_run_plus.sh")), installed["dropcache_run_plus.sh"])
        assertEquals(FolderCheck.Match, hashes.check("8.6-auto"))
    }

    private companion object {
        const val VERSION = "v0.1.3"
    }
}
