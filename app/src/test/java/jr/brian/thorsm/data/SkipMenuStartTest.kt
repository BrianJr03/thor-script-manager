package jr.brian.thorsm.data

import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * "Start without the menu": a start of AynRamScript 8.8 or later gets `nowindow` and runs like any command instead of
 * waiting for the window; an older version, or the setting off, starts as before. The repository's state is read, never
 * collected, since collecting starts its polling, which needs Android's storage APIs.
 */
class SkipMenuStartTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val profile = AynRamScriptProfile
    private val start = AynRamScriptCommands.START_PLUS
    private lateinit var folders: VersionFolders
    private lateinit var hashes: VersionHashes

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, profile) { download }
        hashes = VersionHashes(folders, tmp.newFolder("records"), Dispatchers.Unconfined)
    }

    private fun install(folder: String, ctl: String, conf: String? = null) {
        val dir = folders.folder(folder).apply { mkdirs() }
        File(dir, profile.entry).writeText(ctl)
        File(dir, "dropcache_body.sh").writeText("VERSION=8.8\n")
        File(dir, requireNotNull(profile.windowFile)).writeText("dex")
        File(dir, profile.status.file).writeText("AYNRAMSCRIPT\n2026-12-09 18:03:04  stopped\nautostart: off\n")
        conf?.let { File(dir, requireNotNull(profile.config).file).writeText(it) }
    }

    private fun shell(folder: String) = "sh '${folders.shellPath(folder)}/${profile.entry}'"

    private fun startShell(folder: String) = "AYNRAM_NEWEST=1 ${shell(folder)}"

    @Test
    fun `turned on, a version that takes nowindow starts without the menu and waits for no window`() =
        withScripts(V88, CTL_88, skipOn = true) { scripts, root ->
            coroutineScope {
                val run = async { scripts.run(V88, start) }
                root.started.await()
                assertEquals(listOf("${startShell(V88)} start plus nowindow"), root.commands)
                assertNull(scripts.state.value.windowRun)
                // Stopped before it finishes (finishing refreshes the state, which needs Android's storage APIs).
                run.cancel()
                run.join()
            }
        }

    @Test
    fun `turned on, an older version starts as before and its window is waited for`() =
        withScripts(V87, CTL_87, skipOn = true) { scripts, root ->
            root.finish.complete(Result.success(""))
            assertNull(scripts.run(V87, start))
            assertEquals(listOf("${startShell(V87)} start plus > /dev/null 2>&1 &"), root.commands)
            // Up to 8.7 it is the window, not the menu.
            assertEquals(false, scripts.state.value.windowRun?.menu)
            scripts.stopWatching()
        }

    @Test
    fun `turned off, a version that takes nowindow still opens its window`() =
        withScripts(V88, CTL_88, skipOn = false) { scripts, root ->
            root.finish.complete(Result.success(""))
            assertNull(scripts.run(V88, start))
            assertEquals(listOf("${startShell(V88)} start plus > /dev/null 2>&1 &"), root.commands)
            // 8.8 calls it the menu, and so does the wait dialog.
            assertEquals(true, scripts.state.value.windowRun?.menu)
            scripts.stopWatching()
        }

    @Test
    fun `WINDOW=off in the settings file skips the wait without the argument`() =
        withScripts(V88, CTL_88, skipOn = false, conf = "APPS=com.droiddeck.launcher\nWINDOW=off\n") { scripts, root ->
            coroutineScope {
                val run = async { scripts.run(V88, start) }
                root.started.await()
                assertEquals(listOf("${startShell(V88)} start plus"), root.commands)
                assertNull(scripts.state.value.windowRun)
                run.cancel()
                run.join()
            }
        }

    @Test
    fun `other commands never get the argument`() = withScripts(V88, CTL_88, skipOn = true) { scripts, root ->
        coroutineScope {
            val run = async { scripts.run(V88, AynRamScriptCommands.STOP) }
            root.started.await()
            assertEquals(listOf("${shell(V88)} stop"), root.commands)
            run.cancel()
            run.join()
        }
    }

    private fun withScripts(
        folder: String,
        ctl: String,
        skipOn: Boolean,
        conf: String? = null,
        block: suspend (ScriptRepository, FakeRoot) -> Unit,
    ) {
        install(folder, ctl, conf)
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            hashes.recordNow(folder).getOrThrow()
            val gate = ScriptFileGate(profile, hashes, { TrustAnswer.TRUST }) { folders.shellPath(it) }
            val root = FakeRoot()
            val scripts = ScriptRepository(root, folders, RunHistoryStore(store, profile), gate, scope) { skipOn }
            withTimeout(TIMEOUT_MS) { block(scripts, root) }
        }
    }

    /** A root shell that records each command and holds the first until the test lets it finish. */
    private class FakeRoot : RootCommands {
        val commands = mutableListOf<String>()
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Result<String>>()

        override suspend fun isAvailable(): Boolean = true

        override suspend fun exec(command: String): Result<String> {
            commands += command
            started.complete(Unit)
            return finish.await()
        }

        override suspend fun readFile(path: String): Result<String> = Result.failure(UnsupportedOperationException(path))
    }

    private companion object {
        const val V88 = "8.8-auto"
        const val V87 = "8.7-auto"
        const val CTL_88 = "#   start [plus] [nowindow]\ncase \$arg in plus) mode=plus ;; nowindow) nowindow=1 ;; esac\n"
        const val CTL_87 = "#   start [plus]\ncase \$arg in plus) mode=plus ;; esac\n"
        const val TIMEOUT_MS = 5_000L
    }
}
