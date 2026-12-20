package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.KeyedValue
import jr.brian.thorsm.data.profile.ProfileValidator
import jr.brian.thorsm.data.profile.SaveScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** AynRamScript 9.4's /data/local/tmp/dropcache.locked, and which versions know its `unlock`. */
class LockStateTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `the first line names the locked folder`() {
        val text = """
            1023:1023 2770 /sdcard/Download/AynRamScript/9.4-16gb
            1023:1023 660 /data/media/0/Download/AynRamScript/9.4-16gb/dropcache_ctl.sh
            1023:1023 660 /data/media/0/Download/AynRamScript/9.4-16gb/dropcache.conf
        """.trimIndent()
        assertEquals("/sdcard/Download/AynRamScript/9.4-16gb", LockState.lockedPath(text))
    }

    @Test
    fun `a folder with spaces, other storage names and a trailing slash`() {
        assertEquals("/sdcard/Download/My Scripts", LockState.lockedPath("0:0 775 /sdcard/Download/My Scripts\n"))
        assertEquals("/sdcard/Download/AYNRAMSCRIPT", LockState.lockedPath("1023:1023 2770 /storage/emulated/0/Download/AYNRAMSCRIPT/"))
        assertEquals("/sdcard/Download/x", LockState.lockedPath("1023:1023 2770 /data/media/0/Download/x"))
    }

    @Test
    fun `no file, an empty one or a broken line is nothing locked`() {
        listOf(null, "", "\n", "1023:1023 2770", "1023:1023 2770 relative/path").forEach {
            assertNull(it, LockState.lockedPath(it))
        }
    }

    @Test
    fun `the same folder in any case or storage name`() {
        assertTrue(LockState.sameFolder("/sdcard/Download/AYNRAMSCRIPT", "/sdcard/Download/AynRamScript"))
        assertTrue(LockState.sameFolder("/storage/emulated/0/Download/AynRamScript/", "/sdcard/Download/aynramscript"))
        assertFalse(LockState.sameFolder("/sdcard/Download/AynRamScript/9.4-16gb", "/sdcard/Download/AynRamScript"))
    }

    @Test
    fun `AynRamScript locks from 9_4, whose control script has the LOCKF line, and SaveScript doesn't lock`() = runBlocking<Unit> {
        val spec = requireNotNull(AynRamScriptProfile.lock)
        assertEquals("lock", spec.arg)
        assertEquals("unlock", spec.unlock.args)
        assertEquals("/data/local/tmp/dropcache.locked", spec.stateFile)
        assertEquals(KeyedValue("dropcache_ctl.sh", "LOCKF"), spec.since)
        assertNull(SaveScriptProfile.lock)
        assertFalse("unlock is ThorSM's own, never a button", spec.unlock in AynRamScriptProfile.commands)
        assertEquals(emptyList<String>(), ProfileValidator.problems(AynRamScriptProfile))

        val download = tmp.newFolder("Download")
        val folders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { download }
        File(download, "AynRamScript/9.3-auto").apply { mkdirs() }.resolve("dropcache_ctl.sh")
            .writeText("STAGE=\$DIR/dropcache_stage\n# dropcache.lock is the running copy's pid\n")
        File(download, "AynRamScript/9.4-auto").apply { mkdirs() }.resolve("dropcache_ctl.sh")
            .writeText("STAGE=\$DIR/dropcache_stage\nLOCKF=\$DIR/dropcache.locked       # the locked folder\n")
        // The line tells the versions apart; FolderLock looks for it in the installed copy only, never a folder's.
        assertFalse(folders.knows("9.3-auto", spec.since))
        assertTrue(folders.knows("9.4-auto", spec.since))
    }

    @Test
    fun `a lock state file outside an absolute path is a profile problem`() {
        val spec = requireNotNull(AynRamScriptProfile.lock)
        val broken = AynRamScriptProfile.copy(lock = spec.copy(stateFile = "dropcache.locked; reboot", arg = "lock now"))
        val problems = ProfileValidator.problems(broken)
        assertTrue(problems.toString(), problems.any { "lock state file" in it })
        assertTrue(problems.toString(), problems.any { "lock argument" in it })
    }
}
