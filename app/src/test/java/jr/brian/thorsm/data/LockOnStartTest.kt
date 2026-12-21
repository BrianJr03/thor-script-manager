package jr.brian.thorsm.data

import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.FolderLock
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * ThorSM's own start of AynRamScript 9.4 or later passes `lock`, like the script's launchers, on every start path; an
 * older version, another command, or SaveScript starts as before. The repository's state is read, never collected,
 * since collecting starts its polling, which needs Android's storage APIs.
 */
class LockOnStartTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val start = AynRamScriptCommands.START_PLUS

    @Test
    fun `a 9_4 start without the menu gets lock after nowindow`() = withScripts(V94, CTL_94, skipOn = true) { scripts, root ->
        assertEquals(listOf("${startShell(V94)} start plus nowindow lock"), startAndCancel(scripts, root, V94, start))
    }

    @Test
    fun `a 9_4 start that opens the menu gets lock on its background line`() =
        withScripts(V94, CTL_94, skipOn = false) { scripts, root ->
            root.finish.complete(Result.success(""))
            assertNull(scripts.run(V94, start))
            assertEquals(listOf("${startShell(V94)} start plus lock > /dev/null 2>&1 &"), root.commands)
            scripts.stopWatching()
        }

    @Test
    fun `a 9_3 start gets no lock`() = withScripts(V93, CTL_93, skipOn = true) { scripts, root ->
        assertEquals(listOf("${startShell(V93)} start plus nowindow"), startAndCancel(scripts, root, V93, start))
    }

    @Test
    fun `a 9_3 start that opens the menu gets no lock`() = withScripts(V93, CTL_93, skipOn = false) { scripts, root ->
        root.finish.complete(Result.success(""))
        assertNull(scripts.run(V93, start))
        assertEquals(listOf("${startShell(V93)} start plus > /dev/null 2>&1 &"), root.commands)
        scripts.stopWatching()
    }

    @Test
    fun `other 9_4 commands get no lock`() = withScripts(V94, CTL_94, skipOn = true) { scripts, root ->
        assertEquals(listOf("${shell(V94)} stop"), startAndCancel(scripts, root, V94, AynRamScriptCommands.STOP))
    }

    @Test
    fun `a quiet 9_4 start gets lock and reads the lock right after`() = withScripts(V94, CTL_94, skipOn = false) { scripts, root ->
        root.finish.complete(Result.success(""))
        root.state = "1023:1023 2770 /sdcard/Download/AynRamScript/$V94\n"
        scripts.runQuietly(V94, start)
        assertEquals(listOf("${startShell(V94)} start plus lock"), root.commands)
        assertEquals(listOf(STATE_FILE), root.reads)
        assertEquals(V94, scripts.lockedFolder.value)
    }

    @Test
    fun `a quiet 9_3 start gets no lock and reads no lock`() = withScripts(V93, CTL_93, skipOn = false) { scripts, root ->
        root.finish.complete(Result.success(""))
        scripts.runQuietly(V93, start)
        assertEquals(listOf("${startShell(V93)} start plus"), root.commands)
        assertEquals(emptyList<String>(), root.reads)
    }

    @Test
    fun `a background 9_4 start gets lock, a 9_3 one doesn't`() {
        withScripts(V94, CTL_94, skipOn = false) { scripts, root ->
            root.finish.complete(Result.success(""))
            assertNull(scripts.runInBackground(V94, start))
            assertEquals(listOf("${startShell(V94)} start plus lock > /dev/null 2>&1 &"), root.commands)
        }
        withScripts(V93, CTL_93, skipOn = false) { scripts, root ->
            root.finish.complete(Result.success(""))
            assertNull(scripts.runInBackground(V93, start))
            assertEquals(listOf("${startShell(V93)} start plus > /dev/null 2>&1 &"), root.commands)
        }
    }

    @Test
    fun `SaveScript has no lock, so its start is unchanged`() {
        assertNull(SaveScriptProfile.lock)
        withScripts(SAVESCRIPT, "#!/system/bin/sh\n", skipOn = true, profile = SaveScriptProfile) { scripts, root ->
            root.finish.complete(Result.success(""))
            scripts.runQuietly(SAVESCRIPT, SaveScriptCommands.START)
            assertEquals(listOf("sh '/sdcard/Download/SaveScript/$SAVESCRIPT/savescript_ctl.sh' start"), root.commands)
            assertEquals(emptyList<String>(), root.reads)
        }
    }

    private fun shell(folder: String) = "sh '/sdcard/Download/AynRamScript/$folder/dropcache_ctl.sh'"

    private fun startShell(folder: String) = "AYNRAM_NEWEST=1 ${shell(folder)}"

    /** Runs [command] until the root shell has it, then cancels (finishing refreshes, which needs Android's storage). */
    private suspend fun startAndCancel(scripts: ScriptRepository, root: FakeRoot, folder: String, command: ScriptCommandSpec) =
        coroutineScope {
            val run = async { scripts.run(folder, command) }
            root.started.await()
            run.cancel()
            run.join()
            root.commands
        }

    private fun withScripts(
        folder: String,
        ctl: String,
        skipOn: Boolean,
        profile: ScriptProfile = AynRamScriptProfile,
        block: suspend (ScriptRepository, FakeRoot) -> Unit,
    ) {
        val download = File(tmp.root, "Download-$folder").apply { mkdirs() }
        val folders = VersionFolders(Dispatchers.Unconfined, profile) { download }
        val hashes = VersionHashes(folders, File(tmp.root, "records-$folder").apply { mkdirs() }, Dispatchers.Unconfined)
        folders.folder(folder).apply { mkdirs() }.let { dir ->
            File(dir, profile.entry).writeText(ctl)
            profile.windowFile?.let { File(dir, it).writeText("dex") }
            File(dir, profile.status.file).writeText("AYNRAMSCRIPT\n2026-12-20 18:03:04  stopped\nautostart: off\n")
        }
        TestDataStores.use(File(tmp.root, "thorsm-$folder.preferences_pb")) { store, scope ->
            hashes.recordNow(folder).getOrThrow()
            val gate = ScriptFileGate(profile, hashes, { TrustAnswer.TRUST }) { folders.shellPath(it) }
            val root = FakeRoot()
            val lock = profile.lock?.let { FolderLock(it, root, folders, Dispatchers.Unconfined) }
            val scripts = ScriptRepository(root, folders, RunHistoryStore(store, profile), gate, scope, folderLock = lock) { skipOn }
            withTimeout(TIMEOUT_MS) { block(scripts, root) }
        }
    }

    /** A root shell that records each command and file read, and holds commands until the test lets them finish. */
    private class FakeRoot : RootCommands {
        val commands = mutableListOf<String>()
        val reads = mutableListOf<String>()
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Result<String>>()
        var state = ""

        override suspend fun isAvailable(): Boolean = true

        override suspend fun exec(command: String): Result<String> {
            commands += command
            started.complete(Unit)
            return finish.await()
        }

        override suspend fun readFile(path: String): Result<String> {
            reads += path
            return Result.success(if (path == STATE_FILE) state else "")
        }
    }

    private companion object {
        const val V93 = "9.3-auto"
        const val V94 = "9.4-auto"
        const val SAVESCRIPT = "0.2.0"
        const val STATE_FILE = "/data/local/tmp/dropcache.locked"
        const val CTL_93 = "#   start [plus] [nowindow]\ncase \$arg in plus) mode=plus ;; nowindow) nowindow=1 ;; esac\n"
        const val CTL_94 = "#   start [plus] [nowindow] [lock]\n" +
            "case \$arg in plus) mode=plus ;; nowindow) nowindow=1 ;; lock) lockit=1 ;; esac\n" +
            "LOCKF=\$DIR/dropcache.locked\n"
        const val TIMEOUT_MS = 5_000L
    }
}
