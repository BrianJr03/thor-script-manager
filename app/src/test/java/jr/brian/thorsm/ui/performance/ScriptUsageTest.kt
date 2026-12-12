package jr.brian.thorsm.ui.performance

import jr.brian.thorsm.data.script.ProcessSample
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CPU % from two readings, the rolling window, and reading only while Performance is on screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScriptUsageTest {
    private fun sample(
        uptime: Double?,
        ticks: Long?,
        pid: Int? = PID,
        running: Boolean = true,
        cpus: Int = CPUS,
        hz: Int = ProcessSample.DEFAULT_CLOCK_TICKS,
    ) = ProcessSample(pid, running, cpus, hz, uptime, ticks.takeIf { running }, RSS.takeIf { running }, if (running) 2 else 0)

    @Test
    fun `CPU percent is the share of every core between two readings`() {
        // 240 ticks at 100 Hz is 2.4 s of CPU in 3 s on 8 cores: 10 %.
        assertEquals(10f, requireNotNull(ScriptUsage.cpuPercent(sample(100.0, 1_000), sample(103.0, 1_240))), DELTA)
        // The same on one core is 80 %.
        assertEquals(80f, requireNotNull(ScriptUsage.cpuPercent(sample(100.0, 1_000, cpus = 1), sample(103.0, 1_240, cpus = 1))), DELTA)
        // Another clock rate counts ticks at its own rate.
        assertEquals(5f, requireNotNull(ScriptUsage.cpuPercent(sample(100.0, 0, hz = 200), sample(103.0, 240, hz = 200))), DELTA)
        // Never past 100 %, whatever the clocks say.
        assertEquals(100f, requireNotNull(ScriptUsage.cpuPercent(sample(100.0, 0, cpus = 1), sample(101.0, 10_000, cpus = 1))), DELTA)
    }

    @Test
    fun `no CPU percent without a baseline from the same run`() {
        val after = sample(103.0, 1_240)
        // First reading.
        assertNull(ScriptUsage.cpuPercent(null, after))
        // A restart: another pid.
        assertNull(ScriptUsage.cpuPercent(sample(100.0, 1_000, pid = PID + 1), after))
        // It wasn't running, or isn't now (no pid file is never running).
        assertNull(ScriptUsage.cpuPercent(sample(100.0, null, running = false), after))
        assertNull(ScriptUsage.cpuPercent(sample(100.0, 1_000), sample(103.0, null, running = false)))
        assertNull(ScriptUsage.cpuPercent(sample(100.0, null, pid = null, running = false), after))
        // No uptime to measure against.
        assertNull(ScriptUsage.cpuPercent(sample(null, 1_000), after))
        // The clock didn't move, or CPU time went down (a process left the tree without its parent waiting for it).
        assertNull(ScriptUsage.cpuPercent(sample(103.0, 1_000), after))
        assertNull(ScriptUsage.cpuPercent(sample(100.0, 2_000), after))
    }

    @Test
    fun `readings become points, a stop adds none, and a restart starts a new baseline`() {
        var usage = ScriptUsage().next(sample(0.0, 0))
        assertTrue(usage.loaded)
        assertTrue(usage.running)
        assertNull(usage.cpuPercent)
        assertEquals(RSS, usage.rssKb)
        usage = usage.next(sample(3.0, 240))
        assertEquals(10f, requireNotNull(usage.cpuPercent), DELTA)

        usage = usage.next(sample(6.0, null, running = false))
        assertFalse(usage.running)
        assertNull(usage.cpuPercent)
        assertNull(usage.rssKb)
        assertEquals(2, usage.points.size)

        // Back with a new pid: a point, but no CPU % until the next reading.
        usage = usage.next(sample(9.0, 50, pid = PID + 1))
        assertEquals(3, usage.points.size)
        assertNull(usage.cpuPercent)
        usage = usage.next(sample(12.0, 50, pid = PID + 1))
        assertEquals(0f, requireNotNull(usage.cpuPercent), DELTA)
    }

    @Test
    fun `the window keeps the last five minutes`() {
        var usage = ScriptUsage()
        (0..200).forEach { i -> usage = usage.next(sample(i * 3.0, i * 10L)) }
        val newest = usage.points.last().x
        assertEquals(600L, newest)
        assertTrue(usage.points.all { it.x > newest - ScriptUsage.WINDOW_SECONDS })
        assertEquals((ScriptUsage.WINDOW_SECONDS / 3).toInt(), usage.points.size)
    }

    @Test
    fun `a failed reading keeps the chart and says so`() {
        val usage = ScriptUsage().next(sample(0.0, 0)).failed()
        assertTrue(usage.failed)
        assertFalse(usage.running)
        assertEquals(1, usage.points.size)
        assertFalse(usage.next(sample(3.0, 10)).failed)
    }

    @Test
    fun `the monitor reads only while something collects it`() = runTest {
        var reads = 0
        val monitor = ScriptUsageMonitor(
            read = {
                reads++
                Result.success(sample(reads * 3.0, reads * 10L))
            },
            scope = backgroundScope,
            pollMs = POLL_MS,
        )
        advanceTimeBy(POLL_MS * 5)
        runCurrent()
        assertEquals(0, reads)

        val collector = backgroundScope.launch { monitor.usage.collect {} }
        runCurrent()
        assertEquals(1, reads)
        advanceTimeBy(POLL_MS * 2)
        runCurrent()
        assertEquals(3, reads)
        assertEquals(3, monitor.usage.value.points.size)

        collector.cancel()
        runCurrent()
        advanceTimeBy(POLL_MS * 5)
        runCurrent()
        assertEquals(3, reads)
    }

    @Test
    fun `the monitor turns a root failure into a note`() = runTest {
        val monitor = ScriptUsageMonitor(read = { Result.failure(IllegalStateException("no root")) }, scope = backgroundScope, pollMs = POLL_MS)
        backgroundScope.launch { monitor.usage.collect {} }
        runCurrent()
        assertTrue(monitor.usage.value.failed)
        assertTrue(monitor.usage.value.loaded)
    }

    private companion object {
        const val PID = 4242
        const val CPUS = 8
        const val RSS = 3_200L
        const val POLL_MS = 3_000L
        const val DELTA = 0.001f
    }
}
