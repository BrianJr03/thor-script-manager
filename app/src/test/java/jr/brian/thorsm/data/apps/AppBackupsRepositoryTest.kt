package jr.brian.thorsm.data.apps

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunProgressRepository
import jr.brian.thorsm.data.root.RootCommands
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.settings.TestDataStores
import jr.brian.thorsm.data.snapshots.SnapshotsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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

/**
 * A version folder's app backups: whether the version has them, the app list made through root, and a backup started
 * in the background and followed through its progress file until it's done.
 */
class AppBackupsRepositoryTest {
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
        File(dir, "savescript_ctl.sh").writeText("VERSION=0.1.8\n")
        File(dir, "savescript.conf.example").writeText("DEST=/sdcard/SaveBackups\nAPP_KEEP=3\n")
        File(dir, profile.status.file).writeText("SAVESCRIPT\n2026-12-13 10:00:00  list written (snapshots: 0)\nautostart: on\n")
        File(dir, "savescript.conf").writeText("DEST=\"${dest.path}/sub/folder\"\n")
    }

    @Test
    fun `a version tells it has app backups by APP_KEEP in its example settings`() = withRepository { repository, _ ->
        assertTrue(repository.supported(VERSION))
        File(dir, "savescript.conf.example").writeText("DEST=/sdcard/SaveBackups\n")
        assertFalse(repository.supported(VERSION))
    }

    @Test
    fun `the last list is read without making it again`() = withRepository { repository, root ->
        // Making it again (refresh) goes through ScriptRepository.run, which reads Android's storage state: not here.
        assertNull(repository.read(VERSION))
        File(dir, APPS).writeText("APPS\t1\t0.1.8\nAPP\ta.b\t1\t2\tv\t-\t10\t20\t5\t-\n")
        assertEquals(listOf("a.b"), repository.read(VERSION)?.apps?.map { it.packageName })
        assertTrue(root.commands.isEmpty())
    }

    @Test
    fun `the free space is read on the nearest folder that exists`() = withRepository { repository, _ ->
        // DEST/sub/folder doesn't exist yet: the space is the SaveBackups folder's.
        assertEquals(dest.path.length.toLong(), repository.freeBytes(VERSION))
    }

    @Test
    fun `a backup starts in the background and is followed until it's done`() = withRepository { repository, root ->
        root.onExec = { command ->
            if (command == detachedBackup()) {
                File(dir, PROGRESS).writeText(
                    "PROGRESS\t${System.currentTimeMillis() / 1000}\t0.1.8\t4242\tappbackup\tgamehub.lite\t2026-12-13_101500\tdone\t10\t10\tbytes\t1/1\t0\n",
                )
                File(dir, profile.status.file).writeText(
                    "SAVESCRIPT\n2026-12-13 10:15:30  appbackup: gamehub.lite backed up (2026-12-13_101500, 1300 bytes)\nautostart: on\n",
                )
            }
        }
        assertNull(repository.start(VERSION, AppBackupRequest("gamehub.lite")))
        assertEquals("APP\tgamehub.lite\nGAMEFILES\tskip\n", File(dir, "savescript_app_request.txt").readText())
        assertEquals(detachedBackup(), root.commands.first())
        assertTrue(repository.run.value!!.running)
        // A second start while it runs does nothing.
        assertNull(repository.start(VERSION, AppBackupRequest("other.app")))
        assertEquals(1, root.commands.count { it == detachedBackup() })
        val ended = repository.run.first { it?.end != null }!!
        assertEquals(AppBackupResult.Done("2026-12-13_101500", 1_300), ended.appBackupResult)
        // The snapshots list is made again, quietly, so the new backup shows.
        assertTrue(line("list") in root.commands)
        repository.dismiss()
        assertNull(repository.run.value)
    }

    @Test
    fun `a restore runs in the background with its progress, and its result comes back when it ends`() = withRepository { repository, root ->
        File(dir, "savescript_progress.sh").writeText("# progress\n")
        hashes.recordNow(VERSION).getOrThrow()
        val status = "apprestore: gamehub.lite restored from 2026-12-09_222144 (pre-restore backup 2026-12-13_101500)"
        root.onExec = { command ->
            if (command == detachedRestore()) {
                File(dir, PROGRESS).writeText(
                    "PROGRESS\t${System.currentTimeMillis() / 1000}\t0.1.8\t4242\tapprestore\tgamehub.lite\t2026-12-09_222144\tdone\t10\t10\tbytes\t1/1\t0\t$status\n",
                )
                File(dir, profile.status.file).writeText("SAVESCRIPT\n2026-12-13 10:15:30  $status\nautostart: on\n")
            }
        }
        val outcome = repository.restore(VERSION, AppBackup("gamehub.lite", "2026-12-09_222144", 1, 2, "5.0.9"))
        assertEquals("APP\tgamehub.lite\nID\t2026-12-09_222144\n", File(dir, "savescript_app_request.txt").readText())
        assertEquals(detachedRestore(), root.commands.first())
        assertTrue(outcome is CommandOutcome.Done)
        assertEquals(SaveScriptCommands.APP_RESTORE.id, outcome.command.id)
        assertEquals(RunCommand.APP_RESTORE, repository.run.value?.command)
        assertFalse(repository.run.value!!.running)
    }

    @Test
    fun `a backup that isn't SaveScript's, or a version without restores, never runs`() = withRepository { repository, root ->
        val bad = repository.restore(VERSION, AppBackup("gamehub.lite", "../2026", 1, 2, null))
        assertEquals(R.string.app_restore_invalid, ((bad as CommandOutcome.Failed).message as UiText.Res).id)
        File(dir, "savescript.conf.example").writeText("DEST=/sdcard/SaveBackups\n")
        val old = repository.restore(VERSION, AppBackup("gamehub.lite", "2026-12-09_222144", 1, 2, null))
        assertEquals(R.string.app_backups_needs_update, ((old as CommandOutcome.Failed).message as UiText.Res).id)
        assertFalse(File(dir, "savescript_app_request.txt").exists())
        assertTrue(root.commands.isEmpty())
    }

    @Test
    fun `how many backups are kept comes from the settings`() = withRepository { repository, _ ->
        assertEquals(3, repository.keep(VERSION))
        File(dir, "savescript.conf").writeText("DEST=/sdcard/SaveBackups\nAPP_KEEP=6\n")
        assertEquals(6, repository.keep(VERSION))
    }

    @Test
    fun `an invalid package never reaches the request file`() = withRepository { repository, root ->
        assertEquals(
            R.string.app_backups_invalid,
            (repository.start(VERSION, AppBackupRequest("../x")) as UiText.Res).id,
        )
        assertFalse(File(dir, "savescript_app_request.txt").exists())
        assertTrue(root.commands.isEmpty())
    }

    private fun line(args: String) = CommandLines.shellLine(profile, SaveScriptCommands.LIST.copy(args = args), folders.shellPath(VERSION))

    private fun detachedBackup() = CommandLines.detachedShellLine(profile, SaveScriptCommands.APP_BACKUP, folders.shellPath(VERSION))

    private fun detachedRestore() = CommandLines.detachedShellLine(profile, SaveScriptCommands.APP_RESTORE, folders.shellPath(VERSION))

    /** Runs [block] with a repository over a script repository whose gate trusts the version's files. */
    private fun withRepository(block: suspend (AppBackupsRepository, FakeRoot) -> Unit) {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            hashes.recordNow(VERSION).getOrThrow()
            val root = FakeRoot()
            val gate = ScriptFileGate(profile, hashes, { TrustAnswer.TRUST }) { folders.shellPath(it) }
            val scripts = ScriptRepository(root, folders, RunHistoryStore(store, profile), gate, scope)
            val snapshots = SnapshotsRepository(folders, scripts, games = null, root, Dispatchers.Unconfined)
            // The free space is the folder's path length, so the test can tell which folder was asked.
            val progress = RunProgressRepository(folders, scripts, root, scope, pollMs = POLL_MS)
            val repository = AppBackupsRepository(folders, scripts, snapshots, progress, root, Dispatchers.Unconfined) { it.path.length.toLong() }
            withTimeout(TIMEOUT_MS) { block(repository, root) }
        }
    }

    /** A root shell that records each command and runs [onExec] for it, as the script would. */
    private class FakeRoot : RootCommands {
        val commands = mutableListOf<String>()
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
        const val APPS = "savescript_apps.txt"
        const val PROGRESS = "savescript_progress.txt"
        const val TIMEOUT_MS = 10_000L
        const val POLL_MS = 50L
    }
}
