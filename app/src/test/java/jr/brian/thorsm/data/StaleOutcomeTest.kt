package jr.brian.thorsm.data

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.script.StatusFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class StaleOutcomeTest {
    private val folder = "8.8-auto"
    private val time = LocalDateTime.of(2026, 12, 10, 7, 49, 51)

    private fun done(command: ScriptCommandSpec, state: String?) =
        CommandOutcome.Done(folder, command, state?.let { StatusFile(time, it, true, "") })

    private val started = done(AynRamScriptCommands.START_PLUS, "running (pid 19289), plus. Watching com.droiddeck.launcher, autostart on")
    private val stopped = done(AynRamScriptCommands.STOP, "stopped")

    @Test
    fun `a start that came up is stale once the script stopped`() {
        assertTrue(StaleOutcome.isStale(started, running = false))
        assertFalse(StaleOutcome.isStale(started, running = true))
    }

    @Test
    fun `a stop is stale once the script runs again`() {
        assertTrue(StaleOutcome.isStale(stopped, running = true))
        assertFalse(StaleOutcome.isStale(stopped, running = false))
    }

    @Test
    fun `nothing is stale while root can't tell whether it runs`() {
        assertFalse(StaleOutcome.isStale(started, running = null))
        assertFalse(StaleOutcome.isStale(stopped, running = null))
    }

    @Test
    fun `a menu closed with the script still running says it runs`() {
        val still = done(
            AynRamScriptCommands.START_PLUS,
            "menu closed, nothing changed. Still running (pid 4242), plus. Watching com.droiddeck.launcher, autostart off",
        )
        assertEquals(true, StaleOutcome.claimsRunning(still))
        assertTrue(StaleOutcome.isStale(still, running = false))
    }

    @Test
    fun `results that don't say whether it runs are never stale`() {
        listOf(
            done(AynRamScriptCommands.REPORT, "report written to /sdcard/Download/AYNRAMSCRIPT/8.8-auto/dropcache_report.txt"),
            done(AynRamScriptCommands.APPS, "app list written to /sdcard/Download/AYNRAMSCRIPT/8.8-auto/dropcache_apps.txt"),
            done(AynRamScriptCommands.START_PLUS, "menu closed, nothing changed. Not running: press Start to start it."),
            done(AynRamScriptCommands.START_PLUS, null),
            CommandOutcome.Failed(folder, AynRamScriptCommands.START_PLUS, UiText.Raw("start failed: the script did not come up.")),
            CommandOutcome.Failed(folder, AynRamScriptCommands.STOP, UiText.Raw("stop failed: pid 18342 is still there.")),
        ).forEach { outcome ->
            assertNull(outcome.toString(), StaleOutcome.claimsRunning(outcome))
            assertFalse(outcome.toString(), StaleOutcome.isStale(outcome, running = true))
            assertFalse(outcome.toString(), StaleOutcome.isStale(outcome, running = false))
        }
    }

    @Test
    fun `SaveScript starts and stops follow the same rule`() {
        val start = CommandOutcome.Done("0.1.4", SaveScriptCommands.START, StatusFile(time, "running (pid 5120)", true, ""))
        val stop = CommandOutcome.Done("0.1.4", SaveScriptCommands.STOP, StatusFile(time, "stopped", true, ""))
        assertTrue(StaleOutcome.isStale(start, running = false))
        assertTrue(StaleOutcome.isStale(stop, running = true))
        assertFalse(StaleOutcome.isStale(start, running = true))
    }
}
