package jr.brian.thorsm.data.apps

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunEnd
import jr.brian.thorsm.data.progress.RunProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The request files, how many backups are kept, and how an app backup's end reads for the picker. */
class AppBackupRequestTest {
    private val run = ProgressRun("v0.1.8", RunCommand.APP_BACKUP, "gamehub.lite", 100)

    private fun progress(phase: String, exit: Int? = null) =
        RunProgress(110, "0.1.8", 4242, RunCommand.APP_BACKUP, "gamehub.lite", "2026-12-13_101500", phase, 2, 2, exit = exit)

    @Test
    fun `the request names the app and whether game installs are kept`() {
        assertEquals("APP\tgamehub.lite\nGAMEFILES\tskip\n", AppBackupRequest("gamehub.lite").requestText())
        assertEquals("APP\tapp.gamenative\nGAMEFILES\tkeep\n", AppBackupRequest("app.gamenative", keepGameFiles = true).requestText())
        assertNull(AppBackupRequest("a\nAPP\tother.app").requestText())
        assertNull(AppBackupRequest("").requestText())
    }

    @Test
    fun `a restore request names the app and the backup, both checked`() {
        assertEquals("APP\tgamehub.lite\nID\t2026-12-09_222144\n", AppRestoreRequest("gamehub.lite", "2026-12-09_222144").requestText())
        // Only SaveScript's own id form: no pre-restore suffix, no options, no other lines.
        assertNull(AppRestoreRequest("gamehub.lite", "2026-12-09_222144-prerestore").requestText())
        assertNull(AppRestoreRequest("gamehub.lite", "-rf").requestText())
        assertNull(AppRestoreRequest("gamehub.lite", "2026-12-09_222144\nAPP\tother").requestText())
        assertNull(AppRestoreRequest("../x", "2026-12-09_222144").requestText())
    }

    @Test
    fun `how many backups are kept is read like SaveScript reads it`() {
        val spec = requireNotNull(SaveScriptProfile.appBackups)
        assertEquals(3, AppKeep.of(null, spec))
        assertEquals(3, AppKeep.of("DEST=/sdcard/SaveBackups\n", spec))
        assertEquals(5, AppKeep.of("APP_KEEP=5\n", spec))
        assertEquals(7, AppKeep.of("APP_KEEP=5\nAPP_KEEP=\"7\"\n", spec))
        // 0 keeps one, as app_prune does; a value that isn't a whole number is the default.
        assertEquals(1, AppKeep.of("APP_KEEP=0\n", spec))
        assertEquals(3, AppKeep.of("APP_KEEP=lots\n", spec))
        assertEquals(3, AppKeep.of("# APP_KEEP=9\n", spec))
    }

    @Test
    fun `a backup's result comes from its end, with the id and size the status line names`() {
        assertNull(run.withProgress(progress("data")).appBackupResult)
        val line = "appbackup: gamehub.lite backed up (2026-12-13_101500, 1300000000 bytes)"
        assertEquals(
            AppBackupResult.Done("2026-12-13_101500", 1_300_000_000),
            run.withProgress(progress("done", exit = 0)).copy(end = RunEnd.Done(line)).appBackupResult,
        )
        assertEquals(
            AppBackupResult.Done("2026-12-13_101500", null),
            run.withProgress(progress("done", exit = 0)).copy(end = RunEnd.Done(null)).appBackupResult,
        )
        // A status line alone (no progress was read) still names the backup.
        assertEquals(AppBackupResult.Done("2026-12-13_101500", 1_300_000_000), run.copy(end = RunEnd.Done(line)).appBackupResult)
        assertEquals(
            AppBackupResult.Failed(UiText.Raw("cannot copy base.apk")),
            run.copy(end = RunEnd.Failed(UiText.Raw("cannot copy base.apk"))).appBackupResult,
        )
        assertEquals(AppBackupResult.Failed(UiText.Res(R.string.progress_end_killed)), run.copy(end = RunEnd.Killed).appBackupResult)
    }
}
