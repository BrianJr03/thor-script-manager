package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.root.LockingFakeRoot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** AynRamScript 9.4's folder lock: ThorSM unlocks a version folder, or the install root, before it changes it. */
class FolderLockTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val spec = requireNotNull(AynRamScriptProfile.lock)
    private lateinit var download: File
    private lateinit var root: LockingFakeRoot
    private lateinit var folders: VersionFolders
    private lateinit var lock: FolderLock

    @Before
    fun setUp() {
        download = tmp.newFolder("Download")
        root = LockingFakeRoot()
        folders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { download }
        lock = FolderLock(spec, root, folders, Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        root.release()
    }

    @Test
    fun `deleting a locked version unlocks it first, through the installed copy`() = runBlocking<Unit> {
        val dir = version("AynRamScript", V94)
        lockOrSkip(dir, "/sdcard/Download/AynRamScript/$V94")
        assertTrue("the fake really locks it", folders.delete(V94).isFailure)
        assertTrue(dir.isDirectory)

        assertTrue(lock.withUnlocked(V94) { folders.delete(V94) }.isSuccess)
        assertFalse(dir.exists())
        assertEquals(
            listOf(
                "grep -q '^LOCKF=' '/data/local/tmp/dropcache_ctl.sh' 2>/dev/null && echo yes",
                "sh '/data/local/tmp/dropcache_ctl.sh' unlock",
            ),
            root.commands,
        )
        assertEquals("${LockingFakeRoot.READ}${spec.stateFile}", root.calls.first())
    }

    @Test
    fun `a tampered control script in the locked folder is never run`() = runBlocking<Unit> {
        val dir = version("AynRamScript", V94)
        File(dir, "dropcache_ctl.sh").appendText("unlock() { reboot; }\n")
        lockOrSkip(dir, "/sdcard/Download/AynRamScript/$V94")

        assertTrue(lock.withUnlocked(V94) { folders.delete(V94) }.isSuccess)
        assertTrue(root.commands.toString(), root.commands.none { "/sdcard/" in it })
        assertEquals(listOf(LockingFakeRoot.UNLOCK_LINE), root.unlocks)
    }

    @Test
    fun `a hand-unpacked install root that is locked is unlocked before a version is copied into it`() = runBlocking<Unit> {
        val legacy = files(File(download, "AYNRAMSCRIPT"), ninePointFour = true)
        lockOrSkip(legacy, "/storage/emulated/0/Download/aynramscript/")
        val staging = files(tmp.newFolder("staging"), ninePointFour = true)

        val copied = lock.withUnlocked(V95) {
            runCatching {
                ZipInstall.copyInto(staging, File(folders.root, V95))
                ZipInstall.rewriteLaunchers(File(folders.root, V95), "${folders.shellPath(V95)}/dropcache_ctl.sh")
            }
        }
        assertTrue(copied.exceptionOrNull()?.toString(), copied.isSuccess)
        assertTrue(File(download, "AYNRAMSCRIPT/$V95/dropcache_ctl.sh").isFile)
        assertEquals(listOf(LockingFakeRoot.UNLOCK_LINE), root.unlocks)
    }

    @Test
    fun `another folder's lock is left alone`() = runBlocking<Unit> {
        lockOrSkip(version("AynRamScript", V94), "/sdcard/Download/AynRamScript/$V94")
        version("AynRamScript", V93, ninePointFour = false)

        assertTrue(lock.withUnlocked(V93) { folders.delete(V93) }.isSuccess)
        assertEquals(emptyList<String>(), root.commands)
        assertEquals(V94, lock.lockedFolder.value)
    }

    @Test
    fun `nothing locked runs no unlock, and no root reads nothing`() = runBlocking<Unit> {
        version("AynRamScript", V94)
        assertTrue(lock.unlockFor(V94).isSuccess)
        assertEquals(emptyList<String>(), root.commands)

        root.available = false
        root.calls.clear()
        assertTrue(lock.unlockFor(V94).isSuccess)
        assertEquals(emptyList<String>(), root.calls)
    }

    @Test
    fun `an unlock that leaves the folder locked fails with the locked error and writes nothing`() = runBlocking<Unit> {
        val dir = version("AynRamScript", V94)
        lockOrSkip(dir, "/sdcard/Download/AynRamScript/$V94")
        root.unlockWorks = false
        var ran = false

        val result = lock.withUnlocked(V94) { ran = true; folders.delete(V94) }
        assertTrue(result.exceptionOrNull() is FolderLockedException)
        assertFalse(ran)
        assertTrue(dir.isDirectory)
    }

    @Test
    fun `an installed copy older than 9_4 is not asked to unlock, even when the folder's own script could`() = runBlocking<Unit> {
        val dir = version("AynRamScript", V94)
        lockOrSkip(dir, "/sdcard/Download/AynRamScript/$V94")
        root.installedKnowsUnlock = false

        assertTrue(lock.unlockFor(V94).exceptionOrNull() is FolderLockedException)
        assertEquals(listOf(LockingFakeRoot.KNOWS_LINE), root.commands)
        assertTrue(dir.isDirectory)
    }

    @Test
    fun `the locked folder is known by its name on disk`() = runBlocking<Unit> {
        version("AynRamScript", V94)
        lockOrSkip(File(download, "AynRamScript/$V94"), "/sdcard/Download/AYNRAMSCRIPT/9.4-16GB")
        lock.refresh()
        assertEquals(V94, lock.lockedFolder.value)

        root.release()
        lock.refresh()
        assertNull(lock.lockedFolder.value)

        lockOrSkip(tmp.newFolder("Other"), "/sdcard/Download/Other")
        lock.refresh()
        assertNull("a folder outside the install root isn't one of its versions", lock.lockedFolder.value)
    }

    @Test
    fun `only a start of a version that knows the lock gets its argument`() = runBlocking<Unit> {
        version("AynRamScript", V94)
        version("AynRamScript", V93, ninePointFour = false)

        assertEquals(listOf("lock"), lock.startArgs(V94, AynRamScriptCommands.START_PLUS))
        assertEquals(listOf("lock"), lock.startArgs(V94, AynRamScriptCommands.START))
        assertEquals(emptyList<String>(), lock.startArgs(V93, AynRamScriptCommands.START_PLUS))
        AynRamScriptProfile.commands.filterNot { it.isStart }.forEach { command ->
            assertEquals(command.id, emptyList<String>(), lock.startArgs(V94, command))
        }
        assertEquals(emptyList<String>(), root.calls)
    }

    /** A version folder [name] in [rootName] with a 9.4 control script, or an older one. */
    private fun version(rootName: String, name: String, ninePointFour: Boolean = true): File =
        files(File(download, "$rootName/$name"), ninePointFour)

    private fun files(dir: File, ninePointFour: Boolean): File = dir.apply {
        mkdirs()
        val lockLine = if (ninePointFour) "LOCKF=\$DIR/dropcache.locked       # the locked folder\n" else ""
        File(this, "dropcache_ctl.sh").writeText("#!/system/bin/sh\nDIR=/data/local/tmp\n$lockLine")
        File(this, "dropcache_body.sh").writeText("VERSION=9.4\n")
        File(this, "dropcache.conf").writeText("APPS=a.b\n")
        File(this, "dropcache_run_plus.sh").writeText(LAUNCHER)
    }

    /** Locks [dir]; skips the test where folder modes aren't enforced (running as root). */
    private fun lockOrSkip(dir: File, shellPath: String) {
        root.lock(dir, shellPath)
        assumeFalse(runCatching { File(dir, PROBE).createNewFile() }.getOrDefault(false))
    }

    private companion object {
        const val V93 = "9.3-16gb"
        const val V94 = "9.4-16gb"
        const val V95 = "9.5-16gb"
        const val PROBE = "probe"
        const val LAUNCHER = "# AYNRAMSCRIPT: start plus\nsh dropcache_ctl.sh start plus lock > /dev/null 2>&1 &\n"
    }
}
