package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunEnd
import jr.brian.thorsm.data.progress.RunProgressRepository
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections

/**
 * Restore and export in a version that writes progress: they start in the background, the bottom screen follows them,
 * and once they end their result reads as it did when ThorSM waited for them.
 */
class BackgroundSnapshotsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val profile = SaveScriptProfile
    private lateinit var folders: VersionFolders
    private lateinit var hashes: VersionHashes
    private lateinit var dir: File

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        folders = VersionFolders(Dispatchers.Unconfined, profile) { download }
        hashes = VersionHashes(folders, tmp.newFolder("records"), Dispatchers.Unconfined)
        dir = folders.folder(VERSION).apply { mkdirs() }
        File(dir, "savescript_ctl.sh").writeText("VERSION=0.1.8\n")
        File(dir, "savescript_progress.sh").writeText("PROGF=x\n")
        File(dir, "savescript.conf").writeText("DEST=\"${tmp.newFolder("SaveBackups").path}/\"\n")
        writeStatus("2026-12-13 10:00:00  list written (snapshots: 1)")
    }

    @Test
    fun `a restore runs in the background and its refusal reads as before`() = withRepositories { snapshots, progress, scripts, root ->
        val command = requireNotNull(SaveScriptCommands.restore("dolphin", ID))
        val needsMove = "restore failed: needs-move: the container of x is gone (c), nothing changed"
        root.onExec = { line ->
            if (line == detached(command)) {
                writeStatus("2026-12-13 10:05:00  $needsMove")
                writeProgress("restore", "failed", exit = "1", message = needsMove)
            }
        }
        val outcome = snapshots.restore(VERSION, Snapshot("dolphin", ID, 1, 1, 1, null, states = false))
        assertEquals(needsMove, outcome?.scriptText)
        assertTrue(outcome is CommandOutcome.Failed)
        assertEquals(outcome, scripts.state.value.lastOutcome)
        // Never waited for in the foreground: no busy state, and the run is the one the card shows.
        assertNull(scripts.state.value.busy)
        assertFalse(scripts.state.value.longRun)
        assertEquals(RunCommand.RESTORE, progress.run.value?.command)
        assertEquals("dolphin", progress.run.value?.shownSubject)
        assertTrue(progress.run.value?.end is RunEnd.Failed)
    }

    @Test
    fun `an export runs in the background, then its file is read`() = withRepositories { snapshots, _, scripts, root ->
        val path = "/sdcard/Download/SaveScript-export/dolphin_$ID.savescript.tar"
        root.onExec = { line ->
            if (line == detached(SaveScriptCommands.EXPORT)) {
                val now = System.currentTimeMillis() / 1_000
                File(dir, "savescript_transfer.txt").writeText("TRANSFER\t$now\t0.1.8\texport\tdone\nFILE\t$path\t28650000\n")
                writeStatus("2026-12-13 10:05:00  export: written to $path")
                writeProgress("export", "done", exit = "0", message = "export: written to $path")
            }
        }
        val read = snapshots.export(VERSION, ExportRequest("dolphin", ID))
        assertEquals(path, read.result?.file?.path)
        assertTrue(scripts.state.value.lastOutcome is CommandOutcome.Done)
        assertTrue(root.commands.contains(detached(SaveScriptCommands.EXPORT)))
    }

    private fun writeStatus(line: String) {
        File(dir, profile.status.file).writeText("SAVESCRIPT\n$line\nautostart: on\n")
    }

    private fun writeProgress(command: String, phase: String, exit: String, message: String) {
        val now = System.currentTimeMillis() / 1_000
        val fields = listOf("PROGRESS", "$now", "0.1.8", "4242", command, "dolphin", ID, phase, "1", "1", "bytes", "1/1", exit, message)
        File(dir, "savescript_progress.txt").writeText(fields.joinToString("\t") + "\n")
    }

    private fun detached(command: ScriptCommandSpec) = CommandLines.detachedShellLine(profile, command, folders.shellPath(VERSION))

    private fun withRepositories(block: suspend (SnapshotsRepository, RunProgressRepository, ScriptRepository, FakeRoot) -> Unit) {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            hashes.recordNow(VERSION).getOrThrow()
            val root = FakeRoot()
            val gate = ScriptFileGate(profile, hashes, { TrustAnswer.TRUST }) { folders.shellPath(it) }
            val scripts = ScriptRepository(root, folders, RunHistoryStore(store, profile), gate, scope)
            val progress = RunProgressRepository(folders, scripts, root, scope, pollMs = POLL_MS, pidCheckMs = POLL_MS)
            val snapshots = SnapshotsRepository(folders, scripts, games = null, root, Dispatchers.Unconfined, progress)
            withTimeout(TIMEOUT_MS) { block(snapshots, progress, scripts, root) }
        }
    }

    /** A root shell that records each command and runs [onExec] for it, as the script would. */
    private class FakeRoot : RootCommands {
        val commands: MutableList<String> = Collections.synchronizedList(mutableListOf())
        var onExec: (String) -> Unit = {}

        override suspend fun isAvailable(): Boolean = true

        override suspend fun exec(command: String): Result<String> {
            commands += command
            onExec(command)
            return Result.success("")
        }

        override suspend fun readFile(path: String): Result<String> = Result.failure(UnsupportedOperationException(path))
    }

    private companion object {
        const val VERSION = "v0.1.8"
        const val ID = "2026-12-09_222144"
        const val TIMEOUT_MS = 10_000L
        const val POLL_MS = 50L
    }
}
