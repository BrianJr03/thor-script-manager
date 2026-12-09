package jr.brian.thorsm.domain

import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.StatusFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Running, stopped, stopped unexpectedly (killed) or unknown, and which start Start again runs. */
class RunStateTest {
    private val resolver = ActiveResolver(ZoneOffset.UTC)
    private val at = LocalDateTime.of(2026, 12, 9, 12, 30)

    private fun saveVersion(state: String) = InstalledVersion(
        folderName = "v0.1.1", tag = "v0.1.1", pkg = null, shellPath = "/sdcard/Download/SaveScript/v0.1.1",
        status = StatusFile(at, state, false, ""), fingerprints = listOf("a", "b"), hasConf = false, installedAtMillis = 0,
    )

    private fun probe(running: Boolean) =
        RuntimeProbe("0.1.1", null, if (running) PID else null, running, null, false, listOf("a", "b"))

    @Test
    fun `the process decides running, the status file tells a stop from a kill`() {
        assertEquals(RunState.RUNNING, RunState.of(processRunning = true, statusSaysRunning = true))
        assertEquals(RunState.RUNNING, RunState.of(processRunning = true, statusSaysRunning = false))
        assertEquals(RunState.STOPPED, RunState.of(processRunning = false, statusSaysRunning = false))
        assertEquals(RunState.STOPPED_UNEXPECTEDLY, RunState.of(processRunning = false, statusSaysRunning = true))
        // No root: nothing can be known, whatever the status file says.
        assertNull(RunState.of(processRunning = null, statusSaysRunning = true))
        assertNull(RunState.of(processRunning = null, statusSaysRunning = false))
    }

    @Test
    fun `killed by a root service restart - the status file still says running, no process`() {
        val state = resolver.resolve(listOf(saveVersion("running (pid $PID)")), probe(running = false), emptyList())
        assertEquals("v0.1.1", state.activeFolder)
        assertEquals(false, state.running)
        assertTrue(state.statusRunning)
        assertEquals(RunState.STOPPED_UNEXPECTEDLY, state.runState)
        assertTrue(state.stoppedUnexpectedly)
    }

    @Test
    fun `stopped with Stop - the status file says so`() {
        val state = resolver.resolve(listOf(saveVersion("stopped")), probe(running = false), emptyList())
        assertEquals(RunState.STOPPED, state.runState)
        assertFalse(state.stoppedUnexpectedly)
    }

    @Test
    fun `running is running`() {
        val state = resolver.resolve(listOf(saveVersion("running (pid $PID)")), probe(running = true), emptyList())
        assertEquals(RunState.RUNNING, state.runState)
        assertFalse(state.stoppedUnexpectedly)
    }

    @Test
    fun `without root it is unknown, never stopped unexpectedly`() {
        val state = resolver.resolve(listOf(saveVersion("running (pid $PID)")), probe = null, history = emptyList())
        assertNull(state.runState)
        assertFalse(state.stoppedUnexpectedly)
    }

    @Test
    fun `start again runs the last start of that version, mode included`() {
        val history = listOf(
            RunRecord("8.6-auto", AynRamScriptCommands.START, 1, viaRoot = true),
            RunRecord("8.6-auto", AynRamScriptCommands.START_PLUS, 2, viaRoot = true),
            RunRecord("8.6-auto", AynRamScriptCommands.STOP, 3, viaRoot = true),
            // A later start of another version doesn't count for this one.
            RunRecord("8.5-auto", AynRamScriptCommands.START, 4, viaRoot = true),
        )
        assertEquals(AynRamScriptCommands.START_PLUS, StartAgain.command(AynRamScriptProfile, "8.6-auto", history, statusMode = "basic"))
        assertEquals(AynRamScriptCommands.START, StartAgain.command(AynRamScriptProfile, "8.5-auto", history, statusMode = null))
    }

    @Test
    fun `never started by ThorSM - the status file's mode picks the start`() {
        assertEquals(AynRamScriptCommands.START, StartAgain.command(AynRamScriptProfile, "8.6-auto", emptyList(), statusMode = "basic"))
        assertEquals(AynRamScriptCommands.START_PLUS, StartAgain.command(AynRamScriptProfile, "8.6-auto", emptyList(), statusMode = "plus"))
        // No mode anywhere: the profile's first start.
        assertEquals(AynRamScriptCommands.START_PLUS, StartAgain.command(AynRamScriptProfile, "8.6-auto", emptyList(), statusMode = null))
        assertEquals(SaveScriptCommands.START, StartAgain.command(SaveScriptProfile, "v0.1.1", emptyList(), statusMode = null))
    }

    @Test
    fun `after a boot start, start again keeps the mode the 8_6 status line names`() {
        val basic = StatusFile(at, "running (pid 18342), basic. Watching app.gamenative com.droiddeck.launcher, autostart on", true, "")
        val plus = StatusFile(at, "running (pid 18342), plus. Watching app.gamenative, autostart on", true, "")
        assertEquals(AynRamScriptCommands.START, StartAgain.command(AynRamScriptProfile, "8.6-auto", emptyList(), basic.mode))
        assertEquals(AynRamScriptCommands.START_PLUS, StartAgain.command(AynRamScriptProfile, "8.6-auto", emptyList(), plus.mode))
    }

    @Test
    fun `a profile with no start has nothing to start again`() {
        val noStart = SaveScriptProfile.copy(commands = SaveScriptProfile.commands.filter { it.kind != CommandKind.START })
        assertNull(StartAgain.command(noStart, "v0.1.1", emptyList(), statusMode = null))
    }

    private companion object {
        const val PID = 14647
    }
}
