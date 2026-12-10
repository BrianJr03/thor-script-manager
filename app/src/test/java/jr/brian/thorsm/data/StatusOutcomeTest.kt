package jr.brian.thorsm.data

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.script.StatusFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class StatusOutcomeTest {
    private val folder = "8.6-auto"
    private val before = status(LocalDateTime.of(2026, 12, 9, 8, 16, 22), "stopped")
    private val later = LocalDateTime.of(2026, 12, 9, 8, 40, 0)

    private fun status(time: LocalDateTime?, state: String) = StatusFile(time, state, true, "")

    @Test
    fun `waits while the status is unchanged or has no time`() {
        assertNull(StatusOutcome.after(folder, AynRamScriptCommands.START_PLUS, before, before))
        assertNull(StatusOutcome.after(folder, AynRamScriptCommands.START_PLUS, before, null))
        assertNull(StatusOutcome.after(folder, AynRamScriptCommands.START_PLUS, before, status(null, "running (pid 1), plus")))
    }

    @Test
    fun `a newer running line is done`() {
        val now = status(later, "running (pid 4242), plus. Watching com.droiddeck.launcher, autostart on")
        assertEquals(
            CommandOutcome.Done(folder, AynRamScriptCommands.START_PLUS, now),
            StatusOutcome.after(folder, AynRamScriptCommands.START_PLUS, before, now),
        )
    }

    @Test
    fun `a first status with no baseline counts`() {
        val now = status(later, "running (pid 4242), basic")
        assertEquals(CommandOutcome.Done(folder, AynRamScriptCommands.START, now), StatusOutcome.after(folder, AynRamScriptCommands.START, null, now))
    }

    @Test
    fun `closing the window is done, not failed`() {
        val now = status(later, "window closed, nothing started or changed")
        assertEquals(
            CommandOutcome.Done(folder, AynRamScriptCommands.START_PLUS, now),
            StatusOutcome.after(folder, AynRamScriptCommands.START_PLUS, before, now),
        )
    }

    @Test
    fun `a failed line is failed with the script's words`() {
        val state = "start failed: could not write /sdcard/Download/AynRamScript/8.6-auto/dropcache.conf"
        assertEquals(
            CommandOutcome.Failed(folder, AynRamScriptCommands.START_PLUS, UiText.Raw(state)),
            StatusOutcome.after(folder, AynRamScriptCommands.START_PLUS, before, status(later, state)),
        )
    }

    @Test
    fun `a backup with 0 failed is done`() {
        val now = status(later, "now: 2 backed up, 1 unchanged, 0 missing, 0 unstable, 0 failed")
        assertEquals(
            CommandOutcome.Done("0.1.4", SaveScriptCommands.BACKUP_NOW, now),
            StatusOutcome.after("0.1.4", SaveScriptCommands.BACKUP_NOW, before, now),
        )
    }

    @Test
    fun `a backup with a nonzero failed count is failed with the script's words`() {
        val state = "now: 1 backed up, 0 unchanged, 0 missing, 0 unstable, 1 failed"
        assertEquals(
            CommandOutcome.Failed("0.1.4", SaveScriptCommands.BACKUP_NOW, UiText.Raw(state)),
            StatusOutcome.after("0.1.4", SaveScriptCommands.BACKUP_NOW, before, status(later, state)),
        )
    }

    @Test
    fun `AynRamScript success lines are not failures`() {
        listOf(
            "running (pid 4242), plus. Watching com.droiddeck.launcher com.android.settings, autostart on",
            "running (pid 4242), basic",
            "not running",
            "stopped",
            "window closed, nothing started or changed",
            "window closed, nothing changed. Still running (pid 4242), plus. Watching com.droiddeck.launcher, autostart off",
            "window closed, nothing changed. Not running: press Start to start it.",
            "the window is already open",
            // 8.8 calls the window the menu and adds a standby after Stop in it.
            "menu closed, nothing changed. Still running (pid 4242), plus. Watching com.droiddeck.launcher, autostart off",
            "menu closed, nothing changed. Not running: press Start to start it.",
            "the menu is already open",
            "the menu could not open, nothing changed",
            "stopped. Tap the notification to start again.",
            "closed (notification swiped away)",
            "started the newer copy in /sdcard/Download/AynRamScript/8.7-auto (version 8.7)",
            "report written to /sdcard/Download/AynRamScript/8.7-auto/dropcache_report.txt",
            "app list written to /sdcard/Download/AynRamScript/8.7-auto/dropcache_apps.txt",
            "autostart switched on (plus). It follows the way you last started the script.",
            "autostart switched off",
            "uninstalled. Nothing of it is left on the system; this folder can be deleted.",
        ).forEach {
            assertFalse(it, StatusOutcome.isFailure(it))
            assertNull(it, StatusOutcome.warningOf(it))
        }
    }

    @Test
    fun `AynRamScript failure lines are failures`() {
        listOf(
            "start failed: the running copy (pid 18342) did not stop. Reboot and try again.",
            "start failed: could not copy the script from /sdcard/Download/AynRamScript/8.7-auto to /data/local/tmp",
            "start failed: the script did not come up. The log lines below may say why.",
            "start failed: the window gave back something that is not a package name",
            "start failed: the menu gave back something that is not a package name",
            "start failed: could not write /sdcard/Download/AynRamScript/8.7-auto/dropcache.conf",
            "stop failed: pid 18342 is still there. A reboot stops it for sure.",
            "apps failed: could not read the list of installed apps",
            "autostart failed: cannot write /data/boot_start.sh on this firmware",
        ).forEach { assertTrue(it, StatusOutcome.isFailure(it)) }
    }

    @Test
    fun `SaveScript success lines are not failures`() {
        listOf(
            "now: 2 backed up, 1 unchanged, 0 missing, 0 unstable, 0 failed",
            "now: 0 backed up, 3 unchanged, 0 missing, 0 unstable, 0 failed",
            "watcher ended unexpectedly; now: 2 backed up, 1 unchanged, 0 missing, 0 unstable, 0 failed",
            "running (pid 5120)",
            "stopped",
            "autostart on",
            "autostart off",
            "list written to /sdcard/Download/SaveScript/0.1.4/savescript_list.txt (snapshots: 12)",
            "games written to /sdcard/Download/SaveScript/0.1.4/savescript_games.txt (units: 40)",
            "report written to /sdcard/Download/SaveScript/0.1.4/savescript_report.txt",
            "restore: dolphin 2026-12-09_081622 put back (14 files), pre-restore snapshot 2026-12-09_084000",
            "prune: removed 3 snapshots",
            "uninstalled: removed /data/local/tmp/savescript and the boot line. Backups in /sdcard/SaveBackups are kept",
        ).forEach {
            assertFalse(it, StatusOutcome.isFailure(it))
            assertNull(it, StatusOutcome.warningOf(it))
        }
    }

    @Test
    fun `SaveScript failure lines are failures`() {
        listOf(
            "now: 1 backed up, 0 unchanged, 0 missing, 0 unstable, 1 failed",
            "now: 0 backed up, 0 unchanged, 0 missing, 0 unstable, 10 failed",
            "now failed: 'Dolphin!' is not a valid emulator id",
            "now failed: 'later' is not a reason",
            "restore failed: snapshot damaged, nothing changed (missing files)",
            "restore failed: give an emulator id and a snapshot id",
            "games failed: cannot write /sdcard/Download/SaveScript/0.1.4/savescript_games.txt",
            "start failed: the watcher did not come up",
            "autostart on failed, see the log",
            "uninstall failed: could not remove the line in /data/boot_start.sh",
            "now refused: /data/local/tmp/savescript is a link",
            "watcher ended unexpectedly; restore failed: unsafe snapshot, nothing changed (a link)",
        ).forEach { assertTrue(it, StatusOutcome.isFailure(it)) }
    }

    @Test
    fun `a zero failed count before other counts is still not a failure`() {
        assertFalse(StatusOutcome.isFailure("now: 0 failed, 2 backed up"))
        assertTrue(StatusOutcome.isFailure("now: 3 failed, 2 backed up"))
    }

    @Test
    fun `SaveScript busy lines are a warning to try again`() {
        listOf(
            "now: another snapshot is in progress",
            "start: a snapshot or restore is in progress, try again",
            "uninstall: a snapshot or restore is in progress, try again",
            "prune: a snapshot or restore is in progress",
            "restore: a snapshot or restore is in progress",
            "watcher ended unexpectedly; now: another snapshot is in progress",
        ).forEach {
            assertFalse(it, StatusOutcome.isFailure(it))
            assertEquals(it, StatusWarning.BUSY, StatusOutcome.warningOf(it))
        }
    }

    @Test
    fun `a backup with a nonzero unstable count is a warning that files were still changing`() {
        listOf(
            "now: 1 backed up, 0 unchanged, 0 missing, 1 unstable, 0 failed",
            "now: 0 backed up, 2 unchanged, 0 missing, 12 unstable, 0 failed",
        ).forEach {
            assertFalse(it, StatusOutcome.isFailure(it))
            assertEquals(it, StatusWarning.STILL_CHANGING, StatusOutcome.warningOf(it))
        }
        assertNull(StatusOutcome.warningOf("now: 2 backed up, 1 unchanged, 0 missing, 0 unstable, 0 failed"))
    }

    @Test
    fun `no emulators configured is a warning that points to Watched emulators`() {
        val state = "now: no emulators configured"
        assertFalse(StatusOutcome.isFailure(state))
        assertEquals(StatusWarning.NO_EMULATORS, StatusOutcome.warningOf(state))
        assertEquals(
            UiText.Res(R.string.outcome_warning_no_emulators, listOf(UiText.Res(R.string.section_tools), UiText.Res(R.string.tools_emulators_title))),
            StatusWarning.NO_EMULATORS.advice,
        )
    }

    @Test
    fun `a warning line is a warning outcome with the script's words`() {
        val now = status(later, "now: 1 backed up, 0 unchanged, 0 missing, 1 unstable, 0 failed")
        val outcome = StatusOutcome.after("0.1.4", SaveScriptCommands.BACKUP_NOW, before, now)
        assertEquals(CommandOutcome.Warning("0.1.4", SaveScriptCommands.BACKUP_NOW, now, StatusWarning.STILL_CHANGING), outcome)
        assertEquals(now.state, outcome?.scriptText)
    }

    @Test
    fun `a failure wins over a warning`() {
        val state = "now: 0 backed up, 0 unchanged, 0 missing, 1 unstable, 1 failed"
        assertEquals(
            CommandOutcome.Failed("0.1.4", SaveScriptCommands.BACKUP_NOW, UiText.Raw(state)),
            StatusOutcome.after("0.1.4", SaveScriptCommands.BACKUP_NOW, before, status(later, state)),
        )
    }

    @Test
    fun `the script's text is its status line, never ThorSM's own message`() {
        val state = "running (pid 4242), plus. Watching com.droiddeck.launcher"
        assertEquals(state, CommandOutcome.Done(folder, AynRamScriptCommands.START_PLUS, status(later, state)).scriptText)
        assertNull(CommandOutcome.Done(folder, AynRamScriptCommands.START_PLUS, null).scriptText)
        assertEquals("stop failed", CommandOutcome.Failed(folder, AynRamScriptCommands.STOP, UiText.Raw("stop failed")).scriptText)
        assertNull(CommandOutcome.Failed(folder, AynRamScriptCommands.STOP, UiText.Res(R.string.error_no_launcher)).scriptText)
    }
}
