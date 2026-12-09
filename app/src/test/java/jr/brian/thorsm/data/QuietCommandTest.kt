package jr.brian.thorsm.data

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.TrustRequest
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The games list made in the background at launch: no busy state, no run history and no result banner, and a command
 * the user starts meanwhile shows as busy at once and runs right after it. Its files are checked first like any
 * command's, with nobody to ask. The repository's state is read, never collected, since collecting starts its polling,
 * which needs Android's storage APIs.
 */
class QuietCommandTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val profile = SaveScriptProfile
    private val games = SaveScriptCommands.GAMES
    private val backUp = SaveScriptCommands.BACKUP_NOW
    private val asked = mutableListOf<TrustRequest>()
    private lateinit var folders: VersionFolders
    private lateinit var hashes: VersionHashes

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, profile) { download }
        hashes = VersionHashes(folders, tmp.newFolder("records"), Dispatchers.Unconfined)
        val dir = folders.folder(VERSION).apply { mkdirs() }
        File(dir, SCRIPT).writeText("VERSION=0.1.3\n")
        File(dir, profile.status.file).writeText("SAVESCRIPT\n2026-12-09 18:03:04  games written (units: 45)\nautostart: on\n")
    }

    @Test
    fun `a quiet command shows no busy state and leaves no history or result`() = withScripts { scripts, root, history ->
        coroutineScope {
            val run = async { scripts.runQuietly(VERSION, games) }
            root.started[0].await()
            assertNull(scripts.state.value.busy)
            root.finish[0].complete(Result.success(""))
            assertTrue(run.await() is CommandOutcome.Done)
        }
        assertNull(scripts.state.value.busy)
        assertNull(scripts.state.value.lastOutcome)
        assertEquals(emptyList<Any>(), history.records.first())
        assertEquals(listOf(line(games)), root.commands)
    }

    @Test
    fun `a command started during a quiet one shows busy at once and runs right after it`() = withScripts { scripts, root, history ->
        coroutineScope {
            val quiet = async { scripts.runQuietly(VERSION, games) }
            root.started[0].await()
            val user = async { scripts.run(VERSION, backUp) }
            // The press shows right away, while it waits its turn.
            waitFor { scripts.state.value.busy == Busy(VERSION, backUp) }
            assertEquals(listOf(line(games)), root.commands)
            root.finish[0].complete(Result.success(""))
            quiet.await()
            // Then it goes to the root shell, after the quiet one.
            root.started[1].await()
            assertEquals(listOf(line(games), line(backUp)), root.commands)
            // Stopped before it finishes (finishing refreshes the state, which needs Android's storage APIs).
            user.cancel()
            user.join()
        }
        assertNull(scripts.state.value.busy)
        // Only the user's command would be recorded, and it didn't finish.
        assertEquals(emptyList<Any>(), history.records.first())
    }

    @Test
    fun `without root a quiet command runs nothing`() = withScripts(FakeRoot(available = false)) { scripts, root, _ ->
        assertNull(scripts.runQuietly(VERSION, games))
        assertTrue(root.commands.isEmpty())
        assertNull(scripts.state.value.busy)
    }

    @Test
    fun `a quiet command on a version with no record runs nothing and asks nothing`() =
        withScripts(trusted = false) { scripts, root, _ ->
            val outcome = scripts.runQuietly(VERSION, games) as CommandOutcome.Failed
            assertEquals(UiText.Res(R.string.error_files_untrusted_auto), outcome.message)
            assertNothingRanOrShown(scripts, root)
        }

    @Test
    fun `a quiet command on changed files runs nothing and asks nothing`() = withScripts { scripts, root, _ ->
        File(folders.folder(VERSION), SCRIPT).appendText("reboot\n")
        val outcome = scripts.runQuietly(VERSION, games) as CommandOutcome.Failed
        assertEquals(UiText.Res(R.string.error_files_changed), outcome.message)
        assertNothingRanOrShown(scripts, root)
    }

    /** Nothing went to the root shell, the user wasn't asked to trust the files, and no screen shows anything. */
    private fun assertNothingRanOrShown(scripts: ScriptRepository, root: FakeRoot) {
        assertTrue(root.commands.isEmpty())
        assertEquals(emptyList<TrustRequest>(), asked)
        assertNull(scripts.state.value.busy)
        assertNull(scripts.state.value.lastOutcome)
    }

    private fun line(command: ScriptCommandSpec) =
        CommandLines.shellLine(profile, command, folders.shellPath(VERSION))

    /** Runs [block] with a repository whose gate trusts the version's files when [trusted], and would trust any it asks. */
    private fun withScripts(
        root: FakeRoot = FakeRoot(),
        trusted: Boolean = true,
        block: suspend (ScriptRepository, FakeRoot, RunHistoryStore) -> Unit,
    ) {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            if (trusted) hashes.recordNow(VERSION).getOrThrow()
            val gate = ScriptFileGate(profile, hashes, { request -> asked += request; TrustAnswer.TRUST }) { folders.shellPath(it) }
            val history = RunHistoryStore(store, profile)
            withTimeout(TIMEOUT_MS) { block(ScriptRepository(root, folders, history, gate, scope), root, history) }
        }
    }

    private suspend fun waitFor(check: () -> Boolean) {
        while (!check()) delay(POLL_MS)
    }

    /** A root shell that records each command and holds it until the test lets it finish. */
    private class FakeRoot(private val available: Boolean = true) : RootCommands {
        val commands = mutableListOf<String>()
        val started = List(RUNS) { CompletableDeferred<Unit>() }
        val finish = List(RUNS) { CompletableDeferred<Result<String>>() }

        override suspend fun isAvailable(): Boolean = available

        override suspend fun exec(command: String): Result<String> {
            val run = commands.size
            commands += command
            started[run].complete(Unit)
            return finish[run].await()
        }

        override suspend fun readFile(path: String): Result<String> = Result.failure(UnsupportedOperationException(path))
    }

    private companion object {
        const val VERSION = "v0.1.3"
        const val SCRIPT = "savescript_ctl.sh"
        const val RUNS = 3
        const val TIMEOUT_MS = 5_000L
        const val POLL_MS = 5L
    }
}
