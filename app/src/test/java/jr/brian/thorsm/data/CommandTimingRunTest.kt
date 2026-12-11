package jr.brian.thorsm.data

import jr.brian.thorsm.data.history.CommandTimingStore
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.settings.TestDataStores
import jr.brian.thorsm.domain.CommandEstimate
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
 * A running command shows about how long it takes, from the times kept for it, and a run that doesn't finish keeps no
 * time. Runs are cancelled before they finish, since finishing refreshes the state, which needs Android's storage APIs.
 */
class CommandTimingRunTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val profile = SaveScriptProfile
    private val backUp = SaveScriptCommands.BACKUP_NOW
    private lateinit var folders: VersionFolders
    private lateinit var hashes: VersionHashes

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, profile) { download }
        hashes = VersionHashes(folders, tmp.newFolder("records"), Dispatchers.Unconfined)
        val dir = folders.folder(VERSION).apply { mkdirs() }
        File(dir, SCRIPT).writeText("VERSION=0.1.3\n")
    }

    @Test
    fun `the first run shows no estimate`() = withScripts { scripts, root, _ ->
        assertEquals(Busy(VERSION, backUp), busyWhileRunning(scripts, root))
    }

    @Test
    fun `a run shows the median of the kept times`() = withScripts { scripts, root, timings ->
        listOf(55_000L, 62_000L, 70_000L).forEach { timings.record(backUp.id, it) }
        val busy = busyWhileRunning(scripts, root)
        assertEquals(CommandEstimate(1, CommandEstimate.Scale.MINUTES), busy?.estimate)
        assertEquals(listOf(55_000L, 62_000L, 70_000L), timings.durationsMs(backUp.id))
    }

    /** Starts Back up now, reads the busy state while it runs, then cancels it. */
    private suspend fun busyWhileRunning(scripts: ScriptRepository, root: HeldRoot): Busy? = coroutineScope {
        val run = async { scripts.run(VERSION, backUp) }
        root.started.await()
        val busy = scripts.state.value.busy
        run.cancel()
        run.join()
        busy
    }

    private fun withScripts(block: suspend (ScriptRepository, HeldRoot, CommandTimingStore) -> Unit) {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            hashes.recordNow(VERSION).getOrThrow()
            val gate = ScriptFileGate(profile, hashes, { TrustAnswer.TRUST }) { folders.shellPath(it) }
            val timings = CommandTimingStore(store, profile.id)
            val root = HeldRoot()
            val scripts = ScriptRepository(root, folders, RunHistoryStore(store, profile), gate, scope, timings)
            withTimeout(TIMEOUT_MS) { block(scripts, root, timings) }
        }
    }

    /** A root shell that holds every command until it is cancelled. */
    private class HeldRoot : RootCommands {
        val started = CompletableDeferred<Unit>()

        override suspend fun isAvailable(): Boolean = true

        override suspend fun exec(command: String): Result<String> {
            started.complete(Unit)
            return CompletableDeferred<Result<String>>().await()
        }

        override suspend fun readFile(path: String): Result<String> = Result.failure(UnsupportedOperationException(path))
    }

    private companion object {
        const val VERSION = "v0.1.3"
        const val SCRIPT = "savescript_ctl.sh"
        const val TIMEOUT_MS = 5_000L
    }
}
