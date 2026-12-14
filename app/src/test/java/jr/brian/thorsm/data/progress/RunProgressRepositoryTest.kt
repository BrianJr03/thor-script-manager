package jr.brian.thorsm.data.progress

import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.StatusWarning
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections

/**
 * Long runs started in the background and followed through savescript_progress.txt: to their end, refused as busy,
 * killed, and picked up again after ThorSM was reopened; a version that writes no progress isn't followed.
 */
class RunProgressRepositoryTest {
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
        writeStatus("2026-12-13 10:00:00  list written (snapshots: 0)")
    }

    @Test
    fun `Back up now runs in the background, shows its progress and its result`() = withRepository { repository, scripts, root ->
        root.onExec = { command ->
            if (command == detached(SaveScriptCommands.BACKUP_NOW)) {
                writeProgress("now", "aethersx2", "compress", exit = "-", part = "2/5")
            }
        }
        val outcome = coroutineScope {
            val running = async { repository.runCommand(VERSION, SaveScriptCommands.BACKUP_NOW, subject = null) }
            val seen = repository.run.first { it?.progress != null }!!
            assertEquals(2, seen.progress?.part)
            assertTrue(scripts.state.value.longRun)
            assertNull(scripts.state.value.busy)
            writeStatus("2026-12-13 10:05:00  now: 2 backed up, 3 unchanged, 0 missing, 1 unstable, 0 failed")
            writeProgress("now", "aethersx2", "done", exit = "0", part = "5/5", message = "now: 2 backed up, 3 unchanged, 0 missing, 1 unstable, 0 failed")
            running.await()
        }
        assertEquals(StatusWarning.STILL_CHANGING, (outcome as CommandOutcome.Warning).warning)
        assertEquals(outcome, scripts.state.value.lastOutcome)
        assertFalse(scripts.state.value.longRun)
        assertTrue(repository.run.value?.end is RunEnd.Done)
    }

    @Test
    fun `a run refused as busy writes no progress, and its status line says so`() = withRepository { repository, scripts, root ->
        root.onExec = { command ->
            if (command == detached(SaveScriptCommands.BACKUP_NOW)) writeStatus("2026-12-13 10:05:00  now: another snapshot is in progress")
        }
        val outcome = repository.runCommand(VERSION, SaveScriptCommands.BACKUP_NOW, subject = null)
        assertEquals(StatusWarning.BUSY, (outcome as CommandOutcome.Warning).warning)
        assertTrue(repository.run.value?.end is RunEnd.Refused)
        assertFalse(scripts.state.value.longRun)
    }

    @Test
    fun `a quick second start while one starts is ignored, and the first keeps its card`() = withRepository { repository, scripts, root ->
        root.alive = true
        root.onExec = { command ->
            if (command == detached(SaveScriptCommands.BACKUP_NOW)) writeProgress("now", "aethersx2", "compress", exit = "-", part = "1/6")
        }
        // The panel claims the run before anything async: a second tap finds it taken.
        assertTrue(repository.claim())
        assertTrue(scripts.state.value.longRun)
        assertFalse(repository.claim())
        val outcome = coroutineScope {
            val first = async { repository.runCommand(VERSION, SaveScriptCommands.BACKUP_NOW, subject = null, claimed = true) }
            // Another screen's start while it starts: nothing runs, and no banner.
            val second = repository.runCommand(VERSION, SaveScriptCommands.BACKUP_NOW, subject = null)
            assertTrue(second?.busy == true)
            assertNull(scripts.state.value.lastOutcome)
            val seen = repository.run.first { it?.progress != null }!!
            assertEquals(4242, seen.progress?.pid)
            writeStatus("2026-12-13 10:05:00  now: 6 backed up, 0 failed")
            writeProgress("now", "aethersx2", "done", exit = "0", part = "6/6", message = "now: 6 backed up, 0 failed")
            first.await()
        }
        assertEquals(1, root.commands.count { it == detached(SaveScriptCommands.BACKUP_NOW) })
        assertTrue(outcome is CommandOutcome.Done)
        assertTrue(repository.run.value?.end is RunEnd.Done)
        assertFalse(scripts.state.value.longRun)
        // Free again once it ended.
        assertTrue(repository.claim())
        repository.release()
    }

    @Test
    fun `refused while another run holds the lock, that run is followed and the busy line goes when it ends`() =
        withRepository { repository, scripts, root ->
            root.alive = true
            root.onExec = { command ->
                if (command == detached(SaveScriptCommands.BACKUP_NOW)) {
                    writeProgress("now", "dolphin", "pack", exit = "-", pid = OTHER_PID, time = 0)
                    writeStatus("2026-12-13 10:05:00  now: another snapshot is in progress")
                }
            }
            val outcome = repository.runCommand(VERSION, SaveScriptCommands.BACKUP_NOW, subject = null)
            assertEquals(StatusWarning.BUSY, (outcome as CommandOutcome.Warning).warning)
            val followed = repository.run.value!!
            assertTrue(followed.running)
            assertEquals(OTHER_PID, followed.progress?.pid)
            assertTrue(scripts.state.value.longRun)
            assertTrue(scripts.state.value.lastOutcome?.busy == true)
            writeProgress("now", "dolphin", "done", exit = "0", pid = OTHER_PID, message = "now: 1 backed up, 0 failed")
            assertEquals(RunEnd.Done("now: 1 backed up, 0 failed"), repository.run.first { it?.end != null }?.end)
            assertNull(scripts.state.value.lastOutcome)
            assertFalse(scripts.state.value.longRun)
        }

    @Test
    fun `a run whose process is gone without a last line was killed`() = withRepository { repository, _, root ->
        root.alive = true
        root.onExec = { command ->
            if (command == detached(SaveScriptCommands.BACKUP_NOW)) writeProgress("now", "dolphin", "pack", exit = "-")
        }
        assertNull(repository.start(VERSION, SaveScriptCommands.BACKUP_NOW, subject = null))
        // A second start while one runs is refused.
        assertNotNull(repository.start(VERSION, SaveScriptCommands.BACKUP_NOW, subject = null))
        repository.run.first { it?.progress != null }
        root.alive = false
        assertEquals(RunEnd.Killed, repository.run.first { it?.end != null }?.end)
        repository.dismiss()
        assertNull(repository.run.value)
    }

    @Test
    fun `a run still going when ThorSM opens again is followed, a finished or dead one isn't`() = withRepository { repository, _, root ->
        writeProgress("restore", "dolphin", "copy", exit = "-", done = "3", total = "9", unit = "files")
        root.alive = false
        repository.resume(VERSION)
        assertNull(repository.run.value)
        root.alive = true
        repository.resume(VERSION)
        val run = repository.run.value!!
        assertEquals(RunCommand.RESTORE, run.command)
        assertEquals("dolphin", run.shownSubject)
        assertTrue(run.running)
        writeProgress("restore", "dolphin", "done", exit = "0", message = "restore: dolphin restored")
        assertEquals(RunEnd.Done("restore: dolphin restored"), repository.run.first { it?.end != null }?.end)
        // Ended: nothing to pick up.
        repository.dismiss()
        repository.resume(VERSION)
        assertNull(repository.run.value)
    }

    @Test
    fun `a version that writes no progress isn't followed`() = withRepository { repository, _, _ ->
        // runCommand then runs it through ScriptRepository.run, which reads Android's storage state: not here.
        assertTrue(repository.supported(VERSION))
        File(dir, "savescript_progress.sh").delete()
        assertFalse(repository.supported(VERSION))
        repository.resume(VERSION)
        assertNull(repository.run.value)
    }

    private fun writeStatus(line: String) {
        File(dir, profile.status.file).writeText("SAVESCRIPT\n$line\nautostart: on\n")
    }

    private fun writeProgress(
        command: String,
        subject: String,
        phase: String,
        exit: String,
        done: String = "1",
        total: String = "2",
        unit: String = "bytes",
        part: String = "1/1",
        message: String? = null,
        pid: Int = PID,
        time: Long = System.currentTimeMillis() / 1000,
    ) {
        val fields = listOf("PROGRESS", "$time", "0.1.8", "$pid", command, subject, "-", phase, done, total, unit, part, exit)
        File(dir, profile.progress!!.file).writeText((fields + listOfNotNull(message)).joinToString("\t") + "\n")
    }

    private fun detached(command: ScriptCommandSpec) =
        CommandLines.detachedShellLine(profile, command, folders.shellPath(VERSION))

    /** Runs [block] with a repository over a script repository whose gate trusts the version's files. */
    private fun withRepository(block: suspend (RunProgressRepository, ScriptRepository, FakeRoot) -> Unit) {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            hashes.recordNow(VERSION).getOrThrow()
            val root = FakeRoot()
            val gate = ScriptFileGate(profile, hashes, { TrustAnswer.TRUST }) { folders.shellPath(it) }
            val scripts = ScriptRepository(root, folders, RunHistoryStore(store, profile), gate, scope)
            val repository = RunProgressRepository(folders, scripts, root, scope, pollMs = POLL_MS, pidCheckMs = POLL_MS)
            withTimeout(TIMEOUT_MS) { block(repository, scripts, root) }
        }
    }

    /** A root shell that records each command, runs [onExec] for it as the script would, and answers pid checks. */
    private class FakeRoot : RootCommands {
        val commands: MutableList<String> = Collections.synchronizedList(mutableListOf())
        var onExec: (String) -> Unit = {}

        @Volatile
        var alive: Boolean? = null

        override suspend fun isAvailable(): Boolean = true

        override suspend fun exec(command: String): Result<String> {
            commands += command
            if (command.startsWith(PID_CHECK)) return Result.success(when (alive) { true -> "alive"; false -> "gone"; null -> "" })
            onExec(command)
            return Result.success("")
        }

        override suspend fun readFile(path: String): Result<String> = Result.failure(UnsupportedOperationException(path))
    }

    private companion object {
        const val VERSION = "v0.1.8"
        const val PID = 4242
        const val OTHER_PID = 23751
        const val TIMEOUT_MS = 10_000L
        const val POLL_MS = 50L
        const val PID_CHECK = "[ -d /proc/"
    }
}
