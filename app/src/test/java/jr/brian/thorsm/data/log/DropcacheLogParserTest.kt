package jr.brian.thorsm.data.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DropcacheLogParserTest {
    private val now = LocalDateTime.of(2026, 12, 8, 12, 0)
    private val parser = DropcacheLogParser(now)

    /** Expected counts per real log, from grepping the timestamped lines. */
    private data class Expected(val lines: Int, val starts: Int, val stops: Int, val heartbeats: Int, val drops: Int)

    private val expected = mapOf(
        "real_v72_1201.txt" to Expected(113, 2, 2, 65, 38),
        "real_v7plus_1107.txt" to Expected(238, 1, 0, 108, 127),
        "real_v80_1201.txt" to Expected(30, 1, 0, 15, 12),
        "real_v82_1206.txt" to Expected(12, 1, 0, 6, 0),
        "real_v82_game_1206.txt" to Expected(29, 2, 1, 14, 4),
        "real_v82_locked_1206.txt" to Expected(8, 1, 0, 3, 0),
        "real_v82_revert_1207.txt" to Expected(86, 4, 2, 48, 13),
        "real_v83_1207.txt" to Expected(125, 5, 3, 76, 13),
    )

    @Test
    fun `every real log parses each timestamped line into the right event type`() {
        for ((file, want) in expected) {
            val events = parser.parseEvents(TestLogs.read(file))
            assertEquals("$file lines", want.lines, events.size)
            assertEquals("$file starts", want.starts, events.count { it is LogEvent.Start })
            assertEquals("$file stops", want.stops, events.count { it is LogEvent.Stopped })
            assertEquals("$file heartbeats", want.heartbeats, events.count { it is LogEvent.Heartbeat })
            assertEquals("$file drops", want.drops, events.count { it is LogEvent.Drop })
        }
    }

    @Test
    fun `untimed lines are ignored`() {
        assertTrue(parser.parseEvents(TestLogs.read("real_v1_0741.txt")).isEmpty())
    }

    @Test
    fun `v83 report splits into five sessions`() {
        val sessions = parser.parse(TestLogs.read("real_v83_1207.txt")).sessions
        assertEquals(5, sessions.size)
        assertEquals(listOf(true, true, false, true, false), sessions.map { it.stopped })
        assertEquals(listOf("8.2", "8.2", "8.2", "8.2", "8.3"), sessions.map { it.start?.version })
        assertEquals(LocalDateTime.of(2026, 12, 6, 22, 0, 26), sessions.first().firstTime)
        assertEquals(LocalDateTime.of(2026, 12, 7, 11, 4, 41), sessions.last().firstTime)
    }

    @Test
    fun `v83 start line fields`() {
        val start = parser.parse(TestLogs.read("real_v83_1207.txt")).sessions.last().start
        assertNotNull(start)
        start!!
        assertEquals("16gb", start.tuning)
        assertEquals(true, start.plus)
        assertEquals("normal", start.zone)
        assertEquals(true, start.restore)
        assertEquals(28149, start.pid)
    }

    @Test
    fun `older start line has no tuning`() {
        val start = parser.parseEvents(TestLogs.read("real_v72_1201.txt")).filterIsInstance<LogEvent.Start>().first()
        assertEquals("7.2", start.version)
        assertNull(start.tuning)
        assertNull(start.plus)
        assertEquals(11094, start.pid)
    }

    @Test
    fun `second v83 session summary`() {
        val session = parser.parse(TestLogs.read("real_v83_1207.txt")).sessions[1]
        val summary = session.summary
        assertEquals(4, summary.dropCount)
        assertEquals(listOf("cache", "floor", "cache", "cache"), session.drops.map { it.rule })
        assertEquals(53260L, summary.minFreeKb)
        assertEquals(13 * 60L + 10, summary.duration.seconds)
    }

    @Test
    fun `plus and restore blocks are summed`() {
        val session = parser.parse(TestLogs.read("real_v83_1207.txt")).sessions.last()
        val summary = session.summary
        assertEquals(15, summary.blocksOnlined)
        assertEquals(7 + 22, summary.blocksMoved)
        assertEquals(22, summary.blocksRestored)
        val closed = session.events.filterIsInstance<LogEvent.AppClosed>().single()
        assertEquals("com.droiddeck.launcher", closed.app)
        assertEquals(2, closed.refused)
    }

    @Test
    fun `app sessions end at close and at the next pid`() {
        val session = parser.parse(TestLogs.read("real_v83_1207.txt")).sessions.last()
        val apps = session.appSessions
        assertEquals(listOf(20243, 28834, 30554), apps.map { it.pid })
        assertTrue(apps[1].closedByLog)
        assertEquals(LocalDateTime.of(2026, 12, 7, 11, 11, 21), apps[1].end)
        assertNull("still open", apps[2].end)
    }

    @Test
    fun `heartbeat with all fields`() {
        val hb = parser.parseEvents(
            "12-06 22:01:27 hb free 7832312kB filecache 3289764kB psi_full10 0.01 stall 156ms drops 0 offline_blocks 0 normal_free 7603104kB io_some10 0.09",
        ).single() as LogEvent.Heartbeat
        assertEquals(7832312L, hb.freeKb)
        assertEquals(3289764L, hb.fileCacheKb)
        assertEquals(0.01, hb.psiFull10, 0.0)
        assertEquals(156L, hb.stallMs)
        assertEquals(7603104L, hb.normalFreeKb)
        assertEquals(0.09, hb.ioSome10!!, 0.0)
    }

    @Test
    fun `old heartbeat has no normal_free`() {
        val hb = parser.parseEvents(
            "12-01 19:22:36 hb free 3420456kB filecache 6044912kB psi_full10 0.00 stall 0ms drops 0 offline_blocks 0",
        ).single() as LogEvent.Heartbeat
        assertNull(hb.normalFreeKb)
        assertNull(hb.ioSome10)
    }

    @Test
    fun `drop line and the MB it freed`() {
        val drop = parser.parseEvents(
            "12-06 22:29:40 drop(floor): free 53260kB -> 4460508kB  filecache 6334620kB -> 1733140kB  psi_full10 0.00 normal_free 52044kB",
        ).single() as LogEvent.Drop
        assertEquals("floor", drop.rule)
        assertEquals(4460508L - 53260L, drop.freedKb)
        assertEquals(52044L, drop.normalFreeKb)
    }

    @Test
    fun `9_0 drop line has normal_free and no pools`() {
        val drop = parser.parseEvents(
            "12-12 18:04:11 drop(low): free 412332kB -> 2903116kB  filecache 3120488kB -> 640212kB  psi_full10 0.42 normal_free 98304kB",
        ).single() as LogEvent.Drop
        assertEquals("low", drop.rule)
        assertEquals(0.42, drop.psiFull10, 0.0)
        assertEquals(98304L, drop.normalFreeKb)
        assertNull(drop.poolsKb)
    }

    @Test
    fun `9_1 drop line reads pools and normal_free`() {
        val drop = parser.parseEvents(
            "12-13 21:17:52 drop(floor): free 61204kB -> 3988420kB  filecache 5112804kB -> 1203316kB  psi_full10 1.07 pools 524288kB normal_free 47112kB",
        ).single() as LogEvent.Drop
        assertEquals("floor", drop.rule)
        assertEquals(3988420L - 61204L, drop.freedKb)
        assertEquals(1.07, drop.psiFull10, 0.0)
        assertEquals(524288L, drop.poolsKb)
        assertEquals(47112L, drop.normalFreeKb)
    }

    @Test
    fun `9_1 drop line with unknown pools still reads normal_free`() {
        val drop = parser.parseEvents(
            "12-13 21:18:30 drop(cache): free 902112kB -> 2440876kB  filecache 4410020kB -> 2871256kB  psi_full10 0.00 pools unknown normal_free 51200kB",
        ).single() as LogEvent.Drop
        assertNull(drop.poolsKb)
        assertEquals(51200L, drop.normalFreeKb)
    }

    @Test
    fun `drop line with a field after normal_free`() {
        val drop = parser.parseEvents(
            "12-13 21:19:00 drop(cache): free 902112kB -> 2440876kB  filecache 4410020kB -> 2871256kB  psi_full10 0.00 pools 1024kB normal_free 51200kB later 3",
        ).single() as LogEvent.Drop
        assertEquals(1024L, drop.poolsKb)
        assertEquals(51200L, drop.normalFreeKb)
    }

    @Test
    fun `9_1 drop line feeds normal_free into the samples`() {
        val session = parser.parse(
            "12-13 21:17:52 drop(floor): free 61204kB -> 3988420kB  filecache 5112804kB -> 1203316kB  psi_full10 1.07 pools 524288kB normal_free 47112kB",
        ).sessions.single()
        assertEquals(47112L, session.samples.first().normalFreeKb)
    }

    @Test
    fun `9_1 heartbeat reads pools`() {
        val hb = parser.parseEvents(
            "12-13 21:16:52 hb free 2231004kB filecache 4870112kB psi_full10 0.12 stall 48ms drops 2 offline_blocks 0 pools 524288kB normal_free 61440kB io_some10 0.31",
        ).single() as LogEvent.Heartbeat
        assertEquals(524288L, hb.poolsKb)
        assertEquals(61440L, hb.normalFreeKb)
        assertEquals(0.31, hb.ioSome10!!, 0.0)
    }

    @Test
    fun `9_1 heartbeat with unknown pools`() {
        val hb = parser.parseEvents(
            "12-13 21:16:52 hb free 2231004kB filecache 4870112kB psi_full10 0.12 stall 48ms drops 2 offline_blocks 0 pools unknown normal_free 61440kB io_some10 0.31",
        ).single() as LogEvent.Heartbeat
        assertNull(hb.poolsKb)
        assertEquals(61440L, hb.normalFreeKb)
    }

    @Test
    fun `9_0 heartbeat has no pools`() {
        val hb = parser.parseEvents(
            "12-12 18:03:11 hb free 2231004kB filecache 4870112kB psi_full10 0.12 stall 48ms drops 2 offline_blocks 0 normal_free 61440kB io_some10 0.31",
        ).single() as LogEvent.Heartbeat
        assertNull(hb.poolsKb)
        assertEquals(61440L, hb.normalFreeKb)
    }

    @Test
    fun `back after sleep is a plus run`() {
        val event = parser.parseEvents(
            "12-07 10:00:00 back after 412 s: onlined 3 blocks as Normal and 1 as Movable, moved 2 from Movable to Normal (0 refused), offline now 0",
        ).single() as LogEvent.PlusRun
        assertEquals("back after 412 s", event.reason)
        assertEquals(4, event.plus.onlined)
        assertEquals(2, event.plus.moved)
    }

    @Test
    fun `old plus line counts Movable blocks`() {
        val event = parser.parseEvents(
            "12-01 19:22:36 DroidDeck started (pid 7119): onlined 5 blocks as Movable, offline now 0",
        ).single() as LogEvent.AppStarted
        assertEquals(5, event.plus?.onlinedMovable)
        assertEquals(0, event.plus?.onlinedNormal)
    }

    @Test
    fun `app start without plus`() {
        val event = parser.parseEvents("12-07 10:00:00 com.droiddeck.launcher started (pid 42)").single() as LogEvent.AppStarted
        assertNull(event.plus)
    }

    @Test
    fun `app start keeps the package and no process suffix`() {
        val event = parser.parseEvents("12-07 10:00:00 com.droiddeck.launcher started (pid 42)").single() as LogEvent.AppStarted
        assertEquals("com.droiddeck.launcher", event.app)
        assertNull(event.process)
    }

    @Test
    fun `9_1 game in a second process is its package with the process suffix`() {
        val event = parser.parseEvents(
            "12-07 21:20:05 dev.nxnative.android.peanuts:game started (pid 18412): onlined 4 blocks as Normal and 0 as Movable, moved 2 from Movable to Normal (0 refused), offline now 0",
        ).single() as LogEvent.AppStarted
        assertEquals("dev.nxnative.android.peanuts", event.app)
        assertEquals("game", event.process)
        assertEquals(18412, event.pid)
        assertEquals(4, event.plus?.onlinedNormal)
    }

    @Test
    fun `9_1 app closed in a second process is its package`() {
        val event = parser.parseEvents(
            "12-07 21:40:05 dev.nxnative.android.peanuts:game closed: put 4 blocks back in Movable (0 refused)",
        ).single() as LogEvent.AppClosed
        assertEquals("dev.nxnative.android.peanuts", event.app)
        assertEquals(4, event.restored)
    }

    @Test
    fun `9_1 app session shows the package of a second process`() {
        val session = parser.parse(
            """
            12-07 21:20:00 start v9.1 16gb plus=1 zone=normal restore=1 pid=900
            12-07 21:20:05 dev.nxnative.android.peanuts:game started (pid 18412)
            12-07 21:40:05 dev.nxnative.android.peanuts:game closed: put 4 blocks back in Movable (0 refused)
            """.trimIndent(),
        ).sessions.single()
        val app = session.appSessions.single()
        assertEquals("dev.nxnative.android.peanuts", app.app)
        assertEquals(18412, app.pid)
        assertTrue(app.closedByLog)
    }

    @Test
    fun `the same pid logged again under the package or the process name is one app session`() {
        val session = parser.parse(
            """
            12-07 21:20:00 start v9.1 16gb plus=1 zone=normal restore=1 pid=900
            12-07 21:20:05 dev.nxnative.android.peanuts:game started (pid 18412)
            12-07 21:30:05 dev.nxnative.android.peanuts started (pid 18412)
            """.trimIndent(),
        ).sessions.single()
        val app = session.appSessions.single()
        assertEquals("dev.nxnative.android.peanuts", app.app)
        assertEquals(LocalDateTime.of(2026, 12, 7, 21, 20, 5), app.start)
        assertNull(app.end)
    }

    @Test
    fun `a new pid of the same package starts a new app session`() {
        val session = parser.parse(
            """
            12-07 21:20:05 dev.nxnative.android.peanuts started (pid 18400)
            12-07 21:20:35 dev.nxnative.android.peanuts:game started (pid 18412)
            """.trimIndent(),
        ).sessions.single()
        assertEquals(listOf(18400, 18412), session.appSessions.map { it.pid })
        assertEquals(listOf("dev.nxnative.android.peanuts", "dev.nxnative.android.peanuts"), session.appSessions.map { it.app })
    }

    @Test
    fun `years roll back across new year`() {
        val events = DropcacheLogParser(LocalDateTime.of(2027, 1, 2, 9, 0)).parseEvents(
            "12-31 23:59:00 stopped\n01-01 00:01:00 stopped",
        )
        assertEquals(2026, events[0].time.year)
        assertEquals(2027, events[1].time.year)
    }

    @Test
    fun `lines from an unsynced clock keep the year and the order`() {
        val events = parser.parseEvents(
            "12-02 05:00:00 stopped\n10-03 00:00:05 start v8.0 16gb plus=1 pid=1\n12-02 05:01:00 stopped",
        )
        assertEquals(listOf(2026, 2026, 2026), events.map { it.time.year })
        assertEquals("the unsynced start takes the next good time", LocalDateTime.of(2026, 12, 2, 5, 1), events[1].time)
        assertTrue(events.zipWithNext().all { (a, b) -> !b.time.isBefore(a.time) })
    }

    @Test
    fun `a boot before the clock synced starts at the first synced line`() {
        val sessions = parser.parse(
            "12-06 17:56:39 start v8.0 16gb plus=1 pid=1\n" +
                "10-03 22:57:52 start v8.0 16gb plus=1 pid=2\n" +
                "10-03 22:57:52 ram 15585348kB\n" +
                "12-08 09:00:00 hb free 1000kB filecache 2000kB psi_full10 0.00\n" +
                "12-08 09:10:00 stopped (pid 2)",
        ).sessions
        assertEquals(2, sessions.size)
        assertEquals(LocalDateTime.of(2026, 12, 8, 9, 0), sessions[1].firstTime)
        assertEquals(10L, sessions[1].summary.duration.toMinutes())
    }

    @Test
    fun `log that begins mid-run gets a session without start`() {
        val sessions = parser.parse(
            "12-07 10:00:00 hb free 1000kB filecache 2000kB psi_full10 0.00\n12-07 10:01:00 stopped (pid 9)",
        ).sessions
        assertEquals(1, sessions.size)
        assertNull(sessions[0].start)
        assertTrue(sessions[0].stopped)
        assertFalse(sessions[0].samples.isEmpty())
    }

    @Test
    fun `a swiped away notification ends the session like stopped`() {
        // 8.8: the body logs this line, then ends itself with TERM, so no `stopped` follows.
        val sessions = parser.parse(
            """
            12-07 10:00:00 start v8.8 16gb plus=1 zone=normal restore=1 uid=0 pid=4242
            12-07 10:01:00 hb free 1000kB filecache 2000kB psi_full10 0.00
            12-07 10:02:00 closed (notification swiped away)
            12-07 10:05:00 start v8.8 16gb plus=0 zone=normal restore=1 uid=0 pid=4343
            """.trimIndent(),
        ).sessions
        assertEquals(2, sessions.size)
        assertTrue(sessions[0].stopped)
        assertEquals(LocalDateTime.of(2026, 12, 7, 10, 2), sessions[0].lastTime)
        assertNull((sessions[0].events.last() as LogEvent.Stopped).pid)
        assertFalse(sessions[1].stopped)
    }

    @Test
    fun `8_8 menu lines are other lines`() {
        val events = parser.parseEvents(
            "12-07 10:00:00 no menu (no answer), starting without it. What the menu said:",
        )
        assertTrue(events.single() is LogEvent.Other)
    }

    @Test
    fun `crlf lines parse`() {
        assertEquals(2, parser.parseEvents("12-07 10:00:00 stopped\r\n12-07 10:01:00 stopped\r\n").size)
    }
}
