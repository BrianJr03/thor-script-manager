package jr.brian.thorsm.data.progress

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.Busy
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.StatusWarning
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.ui.progress.RunCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** savescript_progress.txt for every long command, the time left, and how a run is followed to its end. */
class RunProgressTest {
    private fun line(vararg fields: String) = fields.joinToString("\t")

    private fun progress(
        phase: String,
        done: Long = 0,
        total: Long = 0,
        time: Long = 100,
        exit: Int? = null,
        message: String? = null,
        pid: Int = 4242,
        unit: ProgressUnit = ProgressUnit.BYTES,
        command: RunCommand = RunCommand.RESTORE,
    ) = RunProgress(time, "0.1.8", pid, command, "dolphin", "2026-12-13_101500", phase, done, total, unit, exit = exit, message = message)

    private fun status(state: String, minute: Int = 20) = StatusFile(LocalDateTime.of(2026, 12, 13, 10, minute), state, autostart = null, logTail = "")

    @Test
    fun `reads every command's line`() {
        val copy = RunProgressParser.parse(
            line("PROGRESS", "1796872904", "0.1.8", "4242", "restore", "dolphin", "2026-12-13_101500", "copy", "3", "9", "files", "1/1", "-") + "\r\n",
        )!!
        assertEquals(RunCommand.RESTORE, copy.command)
        assertEquals("dolphin", copy.subject)
        assertEquals(ProgressUnit.FILES, copy.unit)
        assertEquals(3f / 9f, copy.fraction)
        assertFalse(copy.finished)
        val now = RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "77", "now", "aethersx2", "-", "compress", "5", "10", "bytes", "2/5", "-"))!!
        assertEquals(2, now.part)
        assertEquals(5, now.parts)
        assertNull(now.id)
        val scan = RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "77", "now", "-", "-", "scan", "0", "0", "-", "1/1", "-"))!!
        assertNull(scan.subject)
        assertNull(scan.fraction)
        val done = RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "77", "export", "dolphin", "x", "done", "9", "9", "bytes", "1/1", "0", "export: written\tto file"))!!
        assertTrue(done.succeeded)
        assertEquals("export: written\tto file", done.message)
        val stopped = RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "77", "move", "gamenative", "-", "failed", "0", "0", "-", "1/1", "1", "stopped"))!!
        assertTrue(stopped.stopped)
        val pre = RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "77", "restore", "dolphin", "-", "prebackup", "0", "0", "-", "1/1", "-", "pack"))!!
        assertEquals("pack", pre.innerPhase)
        for (word in listOf("now", "restore", "move", "export", "import", "appbackup", "apprestore")) {
            assertEquals(word, RunProgressParser.parse(line("PROGRESS", "1", "v", "7", word, "-", "-", "read", "0", "0", "-", "1/1", "-"))?.command?.word)
        }
    }

    @Test
    fun `refuses lines it can't trust`() {
        assertNull(RunProgressParser.parse(""))
        assertNull(RunProgressParser.parse(line("APPPROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "stop", "0", "0", "bytes", "1/1", "-")))
        assertNull(RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "wipe", "a.b", "-", "stop", "0", "0", "bytes", "1/1", "-")))
        assertNull(RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "../x", "-", "stop", "0", "0", "bytes", "1/1", "-")))
        assertNull(RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "stop", "-1", "0", "bytes", "1/1", "-")))
        assertNull(RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "0", "appbackup", "a.b", "-", "stop", "0", "0", "bytes", "1/1", "-")))
        assertNull(RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "Stop Now", "0", "0", "bytes", "1/1", "-")))
        assertNull(RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "stop", "0", "0", "bytes", "1/1", "x")))
        assertNull(RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "-", "stop", "0", "0", "bytes", "1/1")))
        // An unknown unit shows no bar; a bad id is dropped.
        val odd = RunProgressParser.parse(line("PROGRESS", "1", "0.1.8", "4242", "appbackup", "a.b", "../x", "stop", "1", "2", "blocks", "x", "-"))!!
        assertNull(odd.fraction)
        assertNull(odd.id)
        assertEquals(1, odd.parts)
    }

    @Test
    fun `the time left comes from the speed within one stretch`() {
        val first = progress("apk", done = 100, total = 1_100, time = 100)
        // 100 bytes in 10 s, 900 left: 90 s, across phases while the total stays (an app backup's).
        assertEquals(90L, RunEta.secondsLeft(first, progress("data", done = 200, total = 1_100, time = 110)))
        assertNull(RunEta.secondsLeft(first, progress("data", done = 200, total = 1_100, time = 102)))
        assertNull(RunEta.secondsLeft(first, progress("data", done = 100, total = 1_100, time = 130)))
        assertNull(RunEta.secondsLeft(first, progress("data", done = 200, total = 0, time = 130)))
        // Another count (a new phase's total) starts again.
        assertNull(RunEta.secondsLeft(first, progress("copy", done = 200, total = 50, time = 130, unit = ProgressUnit.FILES)))
        val run = ProgressRun("v", RunCommand.RESTORE, "dolphin", 90).withProgress(first).withProgress(progress("data", 200, 1_100, 110))
        assertEquals(90L, run.secondsLeft)
        val next = run.withProgress(progress("copy", 10, 50, 120, unit = ProgressUnit.FILES))
        assertEquals(10L, next.first?.done)
        assertNull(next.secondsLeft)
    }

    @Test
    fun `a reading belongs to the run of its command, start and process`() {
        val run = ProgressRun("v", RunCommand.RESTORE, "dolphin", startedAt = 100)
        assertTrue(RunTracker.belongs(run, progress("unpack", time = 97)))
        assertFalse(RunTracker.belongs(run, progress("unpack", time = 50)))
        assertFalse(RunTracker.belongs(run, progress("unpack", time = 100, command = RunCommand.NOW)))
        val following = run.withProgress(progress("unpack", time = 100))
        assertFalse(RunTracker.belongs(following, progress("copy", time = 101, pid = 99)))
    }

    @Test
    fun `only a status line written since the start, about the command, counts`() {
        val baseline = status("list written", minute = 1)
        assertNull(RunTracker.freshStatus(baseline, baseline, RunCommand.RESTORE))
        assertNull(RunTracker.freshStatus(status("now: 1 backed up"), baseline, RunCommand.RESTORE))
        assertEquals("restore: done", RunTracker.freshStatus(status("restore: done"), baseline, RunCommand.RESTORE)?.state)
        assertEquals("savescript_ctl.sh refused: x", RunTracker.freshStatus(status("savescript_ctl.sh refused: x"), baseline, RunCommand.NOW)?.state)
    }

    @Test
    fun `a run ends done, failed, stopped, killed, refused or silent`() {
        val run = ProgressRun("v", RunCommand.RESTORE, "dolphin", 100)
        val going = run.withProgress(progress("copy", 1, 2))
        // Running: no end, whatever a status line says once progress is in.
        assertNull(RunTracker.endOf(going, status("restore: done"), alive = true, stalled = false))
        assertNull(RunTracker.endOf(run, null, alive = null, stalled = false))
        assertEquals(
            RunEnd.Done("restore: dolphin restored"),
            RunTracker.endOf(run.withProgress(progress("done", 2, 2, exit = 0, message = "restore: dolphin restored")), null, null, false),
        )
        assertEquals(
            RunEnd.Failed(UiText.Raw("restore failed: bad manifest")),
            RunTracker.endOf(run.withProgress(progress("failed", exit = 2, message = "restore failed: bad manifest")), null, null, false),
        )
        assertEquals(RunEnd.Stopped, RunTracker.endOf(run.withProgress(progress("failed", exit = 1, message = "stopped")), null, null, false))
        assertEquals(RunEnd.Killed, RunTracker.endOf(going, null, alive = false, stalled = false))
        // Refused as busy: no progress line, the status line says so.
        val busy = status("restore: a snapshot or restore is in progress")
        assertEquals(RunEnd.Refused(UiText.Raw(busy.state)), RunTracker.endOf(run, busy, null, false))
        assertEquals(RunEnd.Failed(UiText.Raw("restore failed: no such snapshot")), RunTracker.endOf(run, status("restore failed: no such snapshot"), null, false))
        assertEquals(RunEnd.NoAnswer, RunTracker.endOf(going, null, alive = true, stalled = true))
    }

    @Test
    fun `refused while another run goes on, that run is followed instead`() {
        val run = ProgressRun("v", RunCommand.NOW, null, startedAt = 100)
        val refused = RunEnd.Refused(UiText.Raw("now: another snapshot is in progress"))
        val live = progress("compress", 1, 6, time = 98, pid = 23751, command = RunCommand.NOW)
        val instead = RunTracker.followInstead(run, refused, live)!!
        assertEquals(RunCommand.NOW, instead.command)
        assertEquals(23751, instead.progress?.pid)
        assertTrue(instead.running)
        assertTrue(instead.resumed)
        // It knows the run that was refused, so the screen that asked for it can say it didn't start.
        assertEquals(run.copy(end = refused), instead.insteadOf)
        // Nothing else runs, it already ended, or the run wasn't refused: the end stands.
        assertNull(RunTracker.followInstead(run, refused, null))
        assertNull(RunTracker.followInstead(run, refused, live.copy(phase = "done", exit = 0)))
        assertNull(RunTracker.followInstead(run, RunEnd.Killed, live))
        // The run's own line is never "another run".
        val following = run.withProgress(live)
        assertNull(RunTracker.followInstead(following, refused, live))
    }

    @Test
    fun `a refused run whose lock holder is followed reads busy, and busy results are known`() {
        val command = SaveScriptCommands.BACKUP_NOW
        val refused = status("now: another snapshot is in progress")
        val busy = RunProgressRepository.outcomeOf("v", command, end = null, status = refused)
        assertEquals(StatusWarning.BUSY, (busy as CommandOutcome.Warning).warning)
        assertTrue(busy.busy)
        assertTrue(CommandOutcome.Failed("v", command, StatusWarning.BUSY.advice).busy)
        assertFalse(CommandOutcome.Failed("v", command, UiText.Raw("now failed: x")).busy)
        assertFalse(RunProgressRepository.outcomeOf("v", command, RunEnd.Done("now: 1 backed up"), status("now: 1 backed up")).busy)
    }

    @Test
    fun `the result on every screen reads as it did in the foreground`() {
        val command = SaveScriptCommands.BACKUP_NOW
        val unstable = status("now: 1 backed up, 0 unchanged, 0 missing, 1 unstable, 0 failed")
        val warning = RunProgressRepository.outcomeOf("v", command, RunEnd.Done(unstable.state), unstable)
        assertEquals(StatusWarning.STILL_CHANGING, (warning as CommandOutcome.Warning).warning)
        // The status file was read in the same second as the start: the last line's message stands in for it.
        val done = RunProgressRepository.outcomeOf("v", command, RunEnd.Done("now: 2 backed up, 0 failed"), status = null)
        assertEquals("now: 2 backed up, 0 failed", (done as CommandOutcome.Done).status?.state)
        val refused = status("now: another snapshot is in progress")
        val busy = RunProgressRepository.outcomeOf("v", command, RunEnd.Refused(UiText.Raw(refused.state)), refused)
        assertEquals(StatusWarning.BUSY, (busy as CommandOutcome.Warning).warning)
        val needsMove = "restore failed: needs-move: the container of x is gone (c), nothing changed"
        val failed = RunProgressRepository.outcomeOf("v", SaveScriptCommands.RESTORE, RunEnd.Failed(UiText.Raw(needsMove)), status(needsMove))
        assertEquals(needsMove, failed.scriptText)
        assertEquals(
            CommandOutcome.Failed("v", command, UiText.Res(R.string.progress_end_killed)),
            RunProgressRepository.outcomeOf("v", command, RunEnd.Killed, status("now: 1 backed up")),
        )
    }

    @Test
    fun `a long run blocks the other long commands, not Start or Stop`() {
        val snapshot = ScriptSnapshot(profile = SaveScriptProfile, longRun = true)
        assertFalse(snapshot.canRun(SaveScriptCommands.BACKUP_NOW))
        assertTrue(snapshot.canRun(SaveScriptCommands.STOP))
        assertTrue(snapshot.copy(longRun = false).canRun(SaveScriptCommands.BACKUP_NOW))
        assertFalse(snapshot.copy(longRun = false, busy = Busy("v", SaveScriptCommands.STOP)).canRun(SaveScriptCommands.START))
    }

    @Test
    fun `the card shows while it runs and a while after it ended`() {
        val run = ProgressRun("v", RunCommand.NOW, null, startedAt = 100)
        assertNull(RunCard.of(null, null, 0))
        assertEquals(30L, RunCard.of(run, null, 130_000)?.elapsedSeconds)
        val ended = run.copy(end = RunEnd.Done(null), endedAtMs = 200_000)
        assertNull(RunCard.of(ended, null, 205_000)?.elapsedSeconds)
        assertTrue(RunCard.of(ended, null, 205_000) != null)
        assertNull(RunCard.of(ended, null, 200_000 + RunCard.LINGER_DONE_MS))
        // A failure stays longer, so its reason can be read.
        val failed = run.copy(end = RunEnd.Killed, endedAtMs = 200_000)
        assertTrue(RunCard.of(failed, null, 200_000 + RunCard.LINGER_DONE_MS) != null)
        assertNull(RunCard.of(failed, null, 200_000 + RunCard.LINGER_FAILED_MS))
        assertEquals(RunCard.LINGER_FAILED_MS, RunCard.lingerMs(run.copy(end = RunEnd.Refused(UiText.Raw("busy")))))
        // A run found already going doesn't say how long it has run: ThorSM can't tell.
        assertNull(RunCard.of(run.copy(resumed = true), null, 130_000)?.elapsedSeconds)
    }

    @Test
    fun `SaveScript's reasons lose their command word`() {
        assertEquals("Bad manifest", RunCard.reasonText("restore failed: bad manifest"))
        assertEquals("A snapshot or restore is in progress", RunCard.reasonText("move: a snapshot or restore is in progress"))
        assertEquals("Not a script ThorSM trusts", RunCard.reasonText("savescript_ctl.sh refused: not a script ThorSM trusts"))
        assertEquals("Cannot copy base.apk", RunCard.reasonText("cannot copy base.apk"))
    }
}
