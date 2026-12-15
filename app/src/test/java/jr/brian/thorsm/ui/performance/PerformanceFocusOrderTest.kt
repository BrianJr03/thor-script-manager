package jr.brian.thorsm.ui.performance

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.thorsm.data.log.DropcacheLogParser
import jr.brian.thorsm.data.log.SaveScriptLogParser
import jr.brian.thorsm.data.script.ProcessSample
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * D-pad focus in Performance (two sessions, the second shown): Down stops on Reload, the session, the summary and
 * every chart; Up from any session chip goes back to Reload; with no log, Reload is the one control.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class PerformanceFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private val sessions = DropcacheLogParser(LocalDateTime.of(2026, 12, 8, 0, 0)).parse(LOG).sessions

    private fun showPerformance(local: PerformanceLocal) {
        kit.setContent { PerformanceScreen(PerformanceUiState(local), onIntent = {}, onLeaveLeft = {}) }
    }

    private fun showSessions() = showPerformance(PerformanceLocal(loading = false, sessions = sessions, selected = sessions.lastIndex))

    @Test
    fun downVisitsReloadTheSessionTheSummaryAndEveryChart() {
        showSessions()
        kit.focusTag(PerformanceTags.RELOAD)

        val expected = listOf(
            PerformanceTags.RELOAD,
            PerformanceTags.session(sessions.lastIndex),
            PerformanceTags.SUMMARY,
            PerformanceTags.CHART_FREE,
            PerformanceTags.CHART_CACHE,
            PerformanceTags.CHART_PSI,
            PerformanceTags.CHART_NORMAL_FREE,
        )
        assertEquals(expected, kit.walk(Key.DirectionDown))
    }

    @Test
    fun rightVisitsEverySession() {
        showSessions()
        kit.focusTag(PerformanceTags.session(0))

        assertEquals(sessions.indices.map(PerformanceTags::session), kit.walk(Key.DirectionRight).take(sessions.size))
    }

    @Test
    fun upFromAnySessionGoesToReloadThenLiveMemory() {
        showSessions()
        sessions.indices.forEach { index ->
            kit.focusTag(PerformanceTags.session(index))
            kit.press(Key.DirectionUp)
            assertEquals(PerformanceTags.RELOAD, kit.focused())
        }

        kit.press(Key.DirectionUp)
        assertEquals(PerformanceTags.LIVE_MEMORY, kit.focused())
    }

    @Test
    fun downFromLiveMemoryStopsOnReload() {
        showSessions()
        kit.focusTag(PerformanceTags.LIVE_MEMORY)

        kit.press(Key.DirectionDown)

        assertEquals(PerformanceTags.RELOAD, kit.focused())
    }

    @Test
    fun withNoLogReloadIsTheOnlyStop() {
        showPerformance(PerformanceLocal(loading = false))
        kit.focusTag(PerformanceTags.RELOAD)

        assertEquals(listOf(PerformanceTags.RELOAD), kit.walk(Key.DirectionDown))
    }

    @Test
    fun withoutALogDownVisitsTheScriptsUseBothChartsAndBackupStorage() {
        val usage = (0..2).fold(ScriptUsage()) { usage, i ->
            usage.next(ProcessSample(4242, true, 8, ProcessSample.DEFAULT_CLOCK_TICKS, i * 3.0, i * 10L, 3_200L, 2))
        }
        kit.setContent {
            PerformanceScreen(
                PerformanceUiState(PerformanceLocal(loading = false), showLiveMemory = false, showSessions = false, usage = usage, scriptName = "SaveScript", storage = StorageCard(loading = false, listed = true)),
                onIntent = {},
                onLeaveLeft = {},
            )
        }
        kit.focusTag(PerformanceTags.USAGE)

        assertEquals(
            listOf(PerformanceTags.USAGE, PerformanceTags.CHART_CPU, PerformanceTags.CHART_MEMORY, PerformanceTags.STORAGE),
            kit.walk(Key.DirectionDown),
        )
    }

    @Test
    fun withAnEventLogDownVisitsReloadTheSnapshotSizeChartEveryDayThenTheScriptsUse() {
        val events = SaveScriptLogParser(LocalDateTime.of(2026, 12, 14, 12, 0)).parse(EVENT_LOG).events
        val usage = (0..2).fold(ScriptUsage()) { usage, i ->
            usage.next(ProcessSample(4242, true, 8, ProcessSample.DEFAULT_CLOCK_TICKS, i * 3.0, i * 10L, 3_200L, 2))
        }
        kit.setContent {
            PerformanceScreen(
                PerformanceUiState(
                    PerformanceLocal(loading = false, events = events, fromRoot = true),
                    showLiveMemory = false,
                    showSessions = false,
                    showTimeline = true,
                    usage = usage,
                    scriptName = "SaveScript",
                    storage = StorageCard(loading = false, listed = true, kept = setOf(BackupKey("psp", "a"), BackupKey("ps2", "b"))),
                ),
                onIntent = {},
                onLeaveLeft = {},
            )
        }
        kit.focusTag(PerformanceTags.RELOAD)

        assertEquals(
            listOf(
                PerformanceTags.RELOAD,
                PerformanceTags.SNAPSHOT_SIZE,
                PerformanceTags.timeline(0),
                PerformanceTags.timeline(1),
                PerformanceTags.USAGE,
                PerformanceTags.CHART_CPU,
                PerformanceTags.CHART_MEMORY,
                PerformanceTags.STORAGE,
            ),
            kit.walk(Key.DirectionDown),
        )
    }

    private companion object {
        val EVENT_LOG = """
            12-13 10:31:52 backup psp snap=a files=14 changed=3 bytes=4194304 reason=close
            12-13 10:40:00 skip ps2 unchanged
            12-14 08:00:10 backup ps2 snap=b files=2 changed=1 bytes=16777216 reason=interval
        """.trimIndent()

        val LOG = """
            12-07 11:04:41 start v8.3 16gb plus=1 zone=normal restore=1 uid=0 pid=28149 offline_blocks=15
            12-07 11:05:42 hb free 7777688kB filecache 3222320kB psi_full10 0.00 stall 0ms drops 0 offline_blocks 0 normal_free 7684560kB io_some10 1.37
            12-07 11:07:42 hb free 6777688kB filecache 3022320kB psi_full10 0.05 stall 0ms drops 1 offline_blocks 0 normal_free 6684560kB io_some10 0.37
            12-07 12:04:41 start v8.4 16gb plus=1 zone=normal restore=1 uid=0 pid=28150 offline_blocks=15
            12-07 12:05:42 hb free 7777688kB filecache 3222320kB psi_full10 0.00 stall 0ms drops 0 offline_blocks 0 normal_free 7684560kB io_some10 1.37
        """.trimIndent()
    }
}
