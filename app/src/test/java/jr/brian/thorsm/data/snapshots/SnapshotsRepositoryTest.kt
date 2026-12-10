package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.Busy
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
 * The snapshots of a version folder: the list with each header, the list made again in the background after a restore,
 * and the restore itself going through the normal command path. The repository's state is read, never collected, as
 * collecting starts its polling, which needs Android's storage APIs.
 */
class SnapshotsRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val profile = SaveScriptProfile
    private lateinit var folders: VersionFolders
    private lateinit var hashes: VersionHashes
    private lateinit var dest: File
    private lateinit var dir: File

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        dest = tmp.newFolder("SaveBackups")
        folders = VersionFolders(Dispatchers.Unconfined, profile) { download }
        hashes = VersionHashes(folders, tmp.newFolder("records"), Dispatchers.Unconfined)
        dir = folders.folder(VERSION).apply { mkdirs() }
        File(dir, "savescript_ctl.sh").writeText("VERSION=0.1.4\n")
        File(dir, profile.status.file).writeText("SAVESCRIPT\n2026-12-09 22:40:46  list written (snapshots: 3)\nautostart: on\n")
        File(dir, "savescript.conf").writeText("# where snapshots go\nDEST=\"${dest.path}/\"\n")
        File(dir, LIST).writeText(
            """
            SNAP dolphin 2026-12-09_222144 1796872904 28648292 186 2609b 0
            SNAP peanuts 2026-12-09_222152 1796872912 2306 2 0.1.11 0
            SNAP peanuts 2026-12-09_224045-prerestore 1796874045 2381950 36 0.1.11 0
            SNAP peanuts 2026-12-09_230000 1796877600 2306 2 0.1.11 0
            SNAP ../x 2026-12-09_230000 1 1 1 - 0
            """.trimIndent() + "\n",
        )
        meta("dolphin", "2026-12-09_222144", "reason=close\ngames=_shared|RMCE\n")
        meta("peanuts", "2026-12-09_222152", "reason=manual\ngames=010028600EBDA000\n")
        // Copied from another snapshot by hand: its header names that one.
        File(dest, "peanuts/2026-12-09_230000.meta").writeText("id=2026-12-09_222152\nemu=peanuts\nreason=interval\nmanifest:\n")
        // The pre-restore snapshot has no header to read.
    }

    @Test
    fun `read merges each snapshot's own header and leaves out the rest`() = withRepository { repository, root, _ ->
        val data = repository.read(VERSION)
        assertTrue(data.listed)
        assertTrue(root.commands.isEmpty())
        val byId = data.snapshots.associateBy { it.id }
        assertEquals(4, data.snapshots.size)
        assertEquals(SnapshotReason.CLOSE, byId.getValue("2026-12-09_222144").reason)
        assertEquals(SnapshotGames.Chosen(listOf("_shared", "RMCE")), byId.getValue("2026-12-09_222144").games)
        assertEquals(SnapshotGames.Chosen(listOf("010028600EBDA000")), byId.getValue("2026-12-09_222152").games)
        // No header: still a pre-restore snapshot by its id.
        assertTrue(byId.getValue("2026-12-09_224045-prerestore").preRestore)
        assertNull(byId.getValue("2026-12-09_224045-prerestore").games)
        // A header naming another snapshot is not this one's.
        assertNull(byId.getValue("2026-12-09_230000").reason)
    }

    @Test
    fun `without a list nothing is listed, and a DEST ThorSM can't use reads no headers`() = withRepository { repository, _, _ ->
        File(dir, "savescript.conf").writeText("DEST=SaveBackups\n")
        val data = repository.read(VERSION)
        assertTrue(data.snapshots.all { it.reason == null && it.games == null })
        File(dir, LIST).delete()
        assertEquals(SnapshotsData(), repository.read(VERSION))
    }

    @Test
    fun `a quiet refresh makes the list through root, then reads it`() = withRepository { repository, root, scripts ->
        root.finishAll()
        val read = repository.refresh(VERSION, quiet = true)
        assertNull(read.error)
        assertEquals(4, read.data.snapshots.size)
        assertEquals(listOf(line("list")), root.commands)
        // Nothing to show on the other screens.
        assertNull(scripts.state.value.lastOutcome)
        assertNull(scripts.state.value.busy)
    }

    @Test
    fun `without root the list isn't made, and the last one still shows`() = withRepository(FakeRoot(available = false)) { repository, root, _ ->
        val read = repository.refresh(VERSION, quiet = true)
        assertEquals(UiText.Res(R.string.snapshots_needs_root), read.error)
        assertEquals(4, read.data.snapshots.size)
        assertTrue(root.commands.isEmpty())
    }

    @Test
    fun `restore runs restore with the quoted ids through the normal command path`() = withRepository { repository, root, scripts ->
        val snapshot = repository.read(VERSION).snapshots.first { it.emulator == "dolphin" }
        coroutineScope {
            val run = async { repository.restore(VERSION, snapshot) }
            root.started[0].await()
            val command = SaveScriptCommands.restore("dolphin", "2026-12-09_222144")!!
            assertEquals(listOf(line("restore 'dolphin' '2026-12-09_222144'")), root.commands)
            // Busy on every screen while SaveScript works, like any button.
            assertEquals(Busy(VERSION, command), scripts.state.value.busy)
            // Stopped before it finishes (finishing refreshes the state, which needs Android's storage APIs).
            run.cancel()
            run.join()
        }
    }

    @Test
    fun `a snapshot with ids SaveScript would refuse never reaches the root shell`() = withRepository { repository, root, scripts ->
        val bad = Snapshot("dolphin", "x'; reboot; '", 1, 1, 1, null, states = false)
        val outcome = repository.restore(VERSION, bad) as CommandOutcome.Failed
        assertEquals(UiText.Res(R.string.snapshots_invalid), outcome.message)
        assertTrue(root.commands.isEmpty())
        assertNull(scripts.state.value.busy)
    }

    private fun meta(emulator: String, id: String, body: String) {
        File(dest, emulator).mkdirs()
        File(dest, "$emulator/$id.meta").writeText("id=$id\nemu=$emulator\n${body}manifest:\n1\t1\t-\t-\t-\t-\tx\n")
    }

    /** The root shell line that runs the entry script with [args] in the version folder. */
    private fun line(args: String) = CommandLines.shellLine(profile, SaveScriptCommands.LIST.copy(args = args), folders.shellPath(VERSION))

    /** Runs [block] with a repository over a script repository whose gate trusts the version's files. */
    private fun withRepository(
        root: FakeRoot = FakeRoot(),
        block: suspend (SnapshotsRepository, FakeRoot, ScriptRepository) -> Unit,
    ) {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            hashes.recordNow(VERSION).getOrThrow()
            val gate = ScriptFileGate(profile, hashes, { TrustAnswer.TRUST }) { folders.shellPath(it) }
            val scripts = ScriptRepository(root, folders, RunHistoryStore(store, profile), gate, scope)
            withTimeout(TIMEOUT_MS) { block(SnapshotsRepository(folders, scripts, games = null, root, Dispatchers.Unconfined), root, scripts) }
        }
    }

    /** A root shell that records each command and holds it until the test lets it finish ([finishAll] lets them all). */
    private class FakeRoot(private val available: Boolean = true) : RootCommands {
        val commands = mutableListOf<String>()
        val started = List(RUNS) { CompletableDeferred<Unit>() }
        private val finish = List(RUNS) { CompletableDeferred<Result<String>>() }

        fun finishAll() = finish.forEach { it.complete(Result.success("")) }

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
        const val VERSION = "v0.1.4"
        const val LIST = "savescript_list.txt"
        const val RUNS = 3
        const val TIMEOUT_MS = 5_000L
    }
}
