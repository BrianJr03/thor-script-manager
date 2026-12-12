package jr.brian.thorsm.ui.performance

import jr.brian.thorsm.data.script.ProcessSample
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Performance and the bottom screen share one monitor per script: one poll, however many screens collect it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScriptUsageMonitorsTest {
    @Test
    fun `one monitor per script, none for a script without a process`() = runTest {
        val monitors = ScriptUsageMonitors(backgroundScope) { id -> if (id == SAVE) ({ Result.success(sample(0)) }) else null }
        val first = monitors.get(SAVE)
        assertSame(first, monitors.get(SAVE))
        assertNull(monitors.get(OTHER))
    }

    @Test
    fun `two collectors share one poll, which stops when both leave`() = runTest {
        var reads = 0
        val monitors = ScriptUsageMonitors(backgroundScope) { _ ->
            {
                reads++
                Result.success(sample(reads))
            }
        }
        val performance = backgroundScope.launch { requireNotNull(monitors.get(SAVE)).usage.collect {} }
        runCurrent()
        val panel = backgroundScope.launch { requireNotNull(monitors.get(SAVE)).usage.collect {} }
        runCurrent()
        assertEquals(1, reads)

        advanceTimeBy(ScriptUsage.POLL_MS * 3)
        runCurrent()
        // One read per poll, not one per screen.
        assertEquals(4, reads)

        performance.cancel()
        advanceTimeBy(ScriptUsage.POLL_MS)
        runCurrent()
        // The panel still collects.
        assertEquals(5, reads)

        panel.cancel()
        runCurrent()
        advanceTimeBy(ScriptUsage.POLL_MS * 5)
        runCurrent()
        assertEquals(5, reads)
    }

    private fun sample(i: Int) = ProcessSample(PID, true, CPUS, ProcessSample.DEFAULT_CLOCK_TICKS, i * 3.0, i * 10L, RSS, 2)

    private companion object {
        const val SAVE = "savescript"
        const val OTHER = "otherscript"
        const val PID = 4242
        const val CPUS = 8
        const val RSS = 3_200L
    }
}
