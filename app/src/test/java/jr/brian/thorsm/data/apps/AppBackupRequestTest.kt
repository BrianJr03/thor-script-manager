package jr.brian.thorsm.data.apps

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunEnd
import jr.brian.thorsm.data.progress.RunProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The request file, and how an app backup's end reads for the picker. */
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
