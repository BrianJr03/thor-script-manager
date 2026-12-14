package jr.brian.thorsm.data.apps

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.script.StatusFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** savescript_progress.txt (an app backup's line), the request file, the time left, and how a backup's end is told. */
class AppBackupProgressTest {
    private fun line(vararg fields: String) = fields.joinToString("\t")

    private fun progress(phase: AppBackupPhase?, done: Long = 0, total: Long = 0, time: Long = 100, message: String? = null) =
        AppBackupProgress(time, "0.1.8", "gamehub.lite", "2026-12-13_101500", phase, done, total, message)

    @Test
    fun `reads each phase SaveScript writes`() {
        val running = AppProgressParser.parse(
            line("PROGRESS", "1796872904", "0.1.8", "4242", "appbackup", "gamehub.lite", "2026-12-13_101500", "data", "640", "1900", "bytes", "1/1", "-") + "\r\n",
        )!!
        assertEquals(AppBackupProgress(1_796_872_904, "0.1.8", "gamehub.lite", "2026-12-13_101500", AppBackupPhase.DATA, 640, 1_900), running)
        assertFalse(running.finished)
        assertEquals(640f / 1_900, running.fraction!!, 0.0001f)
        // Before the backup has an id, and before the total is known.
        val stop = AppProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "stop", "0", "0", "bytes", "1/1", "-"))!!
        assertNull(stop.id)
        assertNull(stop.fraction)
        assertEquals(AppBackupPhase.STOP, stop.phase)
        val failed = AppProgressParser.parse(
            line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "failed", "0", "0", "bytes", "1/1", "1", "not enough free space in /sdcard/SaveBackups"),
        )!!
        assertTrue(failed.finished)
        assertEquals("not enough free space in /sdcard/SaveBackups", failed.message)
        assertTrue(AppProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "x", "done", "5", "5", "bytes", "1/1", "0"))!!.finished)
        // A phase this version doesn't know is still running.
        val newer = AppProgressParser.parse(line("PROGRESS", "1", "0.2.0", "4242", "appbackup", "a.b", "-", "verify", "5", "5", "bytes", "1/1", "-"))!!
        assertNull(newer.phase)
        assertFalse(newer.finished)
    }

    @Test
    fun `lines that aren't a backup's progress are no progress`() {
        assertNull(AppProgressParser.parse(""))
        // Another command's line in the shared file.
        assertNull(AppProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "restore", "dolphin", "-", "copy", "3", "9", "files", "1/1", "-")))
        assertNull(AppProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "apprestore", "a.b", "-", "stop", "0", "0", "bytes", "1/1", "-")))
        assertNull(AppProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "../x", "-", "stop", "0", "0", "bytes", "1/1", "-")))
        assertNull(AppProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "stop", "-1", "0", "bytes", "1/1", "-")))
        assertNull(AppProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "stop", "0", "0", "bytes", "1/1")))
    }

    @Test
    fun `the request names the app and whether game installs are kept`() {
        assertEquals("APP\tgamehub.lite\nGAMEFILES\tskip\n", AppBackupRequest("gamehub.lite").requestText())
        assertEquals("APP\tapp.gamenative\nGAMEFILES\tkeep\n", AppBackupRequest("app.gamenative", keepGameFiles = true).requestText())
        assertNull(AppBackupRequest("a\nAPP\tother.app").requestText())
        assertNull(AppBackupRequest("").requestText())
    }

    @Test
    fun `the time left comes from the speed between two readings`() {
        val first = progress(AppBackupPhase.APK, done = 100, total = 1_100, time = 100)
        // 100 bytes in 10 s, 900 left: 90 s.
        assertEquals(90L, AppBackupEta.secondsLeft(first, progress(AppBackupPhase.DATA, done = 200, total = 1_100, time = 110)))
        // Too close together, nothing read, or no total: unknown.
        assertNull(AppBackupEta.secondsLeft(first, progress(AppBackupPhase.DATA, done = 200, total = 1_100, time = 102)))
        assertNull(AppBackupEta.secondsLeft(first, progress(AppBackupPhase.DATA, done = 100, total = 1_100, time = 130)))
        assertNull(AppBackupEta.secondsLeft(first, progress(AppBackupPhase.DATA, done = 200, total = 0, time = 130)))
        val run = AppBackupRun("v", "gamehub.lite", 90, progress(AppBackupPhase.DATA, 200, 1_100, 110), first)
        assertEquals(90L, run.secondsLeft)
        assertTrue(run.running)
    }

    @Test
    fun `a backup ends when its progress says done or failed, or a status line says so without it`() {
        fun status(state: String) = StatusFile(LocalDateTime.of(2026, 12, 13, 10, 20), state, autostart = null, logTail = "")
        val done = status("appbackup: gamehub.lite backed up (2026-12-13_101500, 1300000000 bytes)")
        assertNull(AppBackupsRepository.resultOf(progress(AppBackupPhase.DATA, 1, 2), status = null))
        assertEquals(
            AppBackupResult.Done("2026-12-13_101500", 1_300_000_000),
            AppBackupsRepository.resultOf(progress(AppBackupPhase.DONE, 2, 2), done),
        )
        assertEquals(AppBackupResult.Done("2026-12-13_101500", null), AppBackupsRepository.resultOf(progress(AppBackupPhase.DONE, 2, 2), null))
        assertEquals(
            AppBackupResult.Failed(UiText.Raw("cannot copy base.apk")),
            AppBackupsRepository.resultOf(progress(AppBackupPhase.FAILED, message = "cannot copy base.apk"), null),
        )
        // Refused before any progress was written: the status line says why.
        val refused = status("appbackup failed: ThorSM can't back up or restore itself")
        assertEquals(AppBackupResult.Failed(UiText.Raw(refused.state)), AppBackupsRepository.resultOf(null, refused))
        assertEquals(AppBackupResult.Done("2026-12-13_101500", 1_300_000_000), AppBackupsRepository.resultOf(null, done))
    }
}
