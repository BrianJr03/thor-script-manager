package jr.brian.thorsm.data.script

import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.root.RootCommands
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessStatsProbeTest {
    @Test
    fun `parses a running tree`() {
        val sample = ProcessStatsProbe.parse("pid=4242|running=1|cpus=8|hz=100|uptime=12345.67|ticks=340|procs=3|rss=18200\n")
        assertEquals(
            ProcessSample(pid = 4242, running = true, cpus = 8, clockTicks = 100, uptimeSeconds = 12345.67, cpuTicks = 340, rssKb = 18200, processes = 3),
            sample,
        )
    }

    @Test
    fun `a stale pid is not running and has nothing to count`() {
        val sample = ProcessStatsProbe.parse("pid=99|running=0|cpus=8|hz=100|uptime=50.00|ticks=|procs=0|rss=")
        assertEquals(99, sample.pid)
        assertFalse(sample.running)
        assertNull(sample.cpuTicks)
        assertNull(sample.rssKb)
        assertEquals(50.0, requireNotNull(sample.uptimeSeconds), 0.0)
    }

    @Test
    fun `no pid file is not running`() {
        val sample = ProcessStatsProbe.parse("pid=|running=|cpus=8|hz=100|uptime=50.00|ticks=|procs=0|rss=")
        assertNull(sample.pid)
        assertFalse(sample.running)
    }

    @Test
    fun `a tree gone between the pid check and the read counts nothing`() {
        val sample = ProcessStatsProbe.parse("pid=4242|running=1|cpus=8|hz=100|uptime=50.00|ticks=0|procs=0|rss=0")
        assertTrue(sample.running)
        assertNull(sample.cpuTicks)
        assertNull(sample.rssKb)
    }

    @Test
    fun `missing core count and clock ticks fall back to one core and USER_HZ`() {
        val sample = ProcessStatsProbe.parse("pid=4242|running=1|cpus=|hz=0|uptime=x|ticks=10|procs=1|rss=100")
        assertEquals(1, sample.cpus)
        assertEquals(ProcessSample.DEFAULT_CLOCK_TICKS, sample.clockTicks)
        assertNull(sample.uptimeSeconds)
        assertEquals(10L, sample.cpuTicks)
    }

    @Test
    fun `garbage reads as unknown, never throws`() {
        val sample = ProcessStatsProbe.parse("sh: awk: not found")
        assertFalse(sample.running)
        assertNull(sample.pid)
        assertEquals(0, sample.processes)
    }

    @Test
    fun `the probe reads SaveScript's pid file and checks its command line, and prints one line`() {
        val command = ProcessStatsProbe.command(SaveScriptProfile.runtime)
        assertTrue(command, command.startsWith("p=$(cat /data/local/tmp/savescript/watch.lock/pid 2>/dev/null); "))
        assertTrue(command, "grep -c savescript_watch /proc/\$p/cmdline" in command)
        assertTrue(command, "/proc/[0-9]*/stat" in command)
        assertTrue(command, "VmRSS" in command)
        assertFalse(command, '\n' in command)
        // One echo at the end prints every field.
        val echo = command.substringAfterLast("echo \"")
        assertEquals(1, Regex("echo \"").findAll(command).count())
        listOf("pid=", "running=", "cpus=", "hz=", "uptime=", "ticks=", "procs=", "rss=").forEach { assertTrue(it, it in echo) }
    }

    @Test
    fun `a runtime without a pid file prints only the device fields`() {
        val command = ProcessStatsProbe.command(SaveScriptProfile.runtime.copy(pidFile = null))
        assertFalse(command, "/proc/[0-9]*/stat" in command)
        assertFalse(ProcessStatsProbe.parse("pid=|running=|cpus=8|hz=100|uptime=1.00").running)
    }

    @Test
    fun `the reader runs the probe through root and passes on a failure`() = runBlocking {
        val root = FakeRoot()
        val reader = ProcessStatsReader(root, SaveScriptProfile.runtime)
        assertEquals(7, reader.read().getOrThrow().pid)
        assertEquals(ProcessStatsProbe.command(SaveScriptProfile.runtime), root.commands.single())
        root.fail = true
        assertTrue(reader.read().isFailure)
    }

    private class FakeRoot : RootCommands {
        val commands = mutableListOf<String>()
        var fail = false

        override suspend fun isAvailable(): Boolean = !fail

        override suspend fun exec(command: String): Result<String> {
            commands += command
            return if (fail) Result.failure(IllegalStateException("no root")) else Result.success(OUTPUT)
        }

        override suspend fun readFile(path: String): Result<String> = Result.success("")
    }

    private companion object {
        const val OUTPUT = "pid=7|running=1|cpus=4|hz=100|uptime=1.00|ticks=5|procs=1|rss=10"
    }
}
