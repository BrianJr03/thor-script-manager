package jr.brian.thorsm.data

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.script.StatusFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `the script's text is its status line, never ThorSM's own message`() {
        val state = "running (pid 4242), plus. Watching com.droiddeck.launcher"
        assertEquals(state, CommandOutcome.Done(folder, AynRamScriptCommands.START_PLUS, status(later, state)).scriptText)
        assertNull(CommandOutcome.Done(folder, AynRamScriptCommands.START_PLUS, null).scriptText)
        assertEquals("stop failed", CommandOutcome.Failed(folder, AynRamScriptCommands.STOP, UiText.Raw("stop failed")).scriptText)
        assertNull(CommandOutcome.Failed(folder, AynRamScriptCommands.STOP, UiText.Res(R.string.error_no_launcher)).scriptText)
    }
}
