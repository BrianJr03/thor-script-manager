package jr.brian.thorsm.ui.performance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.log.AppSession
import jr.brian.thorsm.data.log.DropcacheLogParser
import jr.brian.thorsm.data.log.ScriptSession
import jr.brian.thorsm.ui.components.ChartMarker
import jr.brian.thorsm.ui.components.ChartPoint
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.LiveMemoryStrip
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.TimeSeriesChart
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.formatDuration
import jr.brian.thorsm.ui.formatKb
import jr.brian.thorsm.ui.formatTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.SectionPane
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale

/**
 * The active script's log as sessions, charts and summaries, plus live memory, the script's own CPU and memory, and
 * the space its backups take.
 */
@Composable
fun PerformanceScreen(
    state: PerformanceUiState,
    onIntent: (PerformanceIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reload = remember { FocusRequester() }
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        val subtitle = when {
            state.showSessions -> stringResource(R.string.performance_subtitle)
            state.showTimeline -> stringResource(R.string.performance_subtitle_timeline, state.scriptName)
            else -> stringResource(R.string.performance_subtitle_usage, state.scriptName)
        }
        SectionHeader(stringResource(R.string.performance_title), subtitle = subtitle)
        if (state.showLiveMemory) {
            LiveMemoryStrip(
                state.memory,
                Modifier
                    .testTag(PerformanceTags.LIVE_MEMORY)
                    // Reload sits at the right end of the row below, which the D-pad would pass by for the chips.
                    .focusProperties { if (state.showLog && !state.local.loading) down = reload },
            )
        }
        if (state.showSessions) LogSessions(state, reload, onIntent)
        if (state.showTimeline) LogTimeline(state, reload, onIntent)
        state.usage?.let { ScriptUsageCards(it, state.scriptName, backupNote = state.backups) }
        state.storage?.let { BackupStorageCard(it) }
    }
}

/** The log's sessions: where it was read from with Reload, the session chips, and the chosen session's cards. */
@Composable
private fun LogSessions(state: PerformanceUiState, reload: FocusRequester, onIntent: (PerformanceIntent) -> Unit) {
    SourceRow(state, reload, onReload = { onIntent(PerformanceIntent.Reload) })
    val local = state.local
    when {
        local.loading && local.sessions.isEmpty() -> Note(stringResource(R.string.performance_loading))
        local.sessions.isEmpty() -> Note(local.error?.let { stringResource(R.string.performance_error, it) } ?: stringResource(R.string.performance_empty))
        else -> {
            // Up from the chips goes to Reload: the full-width card above it is nearer to a chip on the left.
            SessionPicker(local.sessions, local.selected, upTo = reload.takeUnless { local.loading }) {
                onIntent(PerformanceIntent.Select(it))
            }
            state.session?.let { session ->
                SessionSummaryCard(session, latest = state.sessionIsLatest, Modifier.testTag(PerformanceTags.SUMMARY))
                if (session.samples.isEmpty()) Note(stringResource(R.string.performance_no_samples)) else SessionCharts(session)
                AppSessionsCard(session.appSessions)
            }
        }
    }
}

/** An event log: where it was read from with Reload, then its backed-up chart and timeline. */
@Composable
private fun LogTimeline(state: PerformanceUiState, reload: FocusRequester, onIntent: (PerformanceIntent) -> Unit) {
    SourceRow(state, reload, onReload = { onIntent(PerformanceIntent.Reload) })
    val local = state.local
    when {
        local.loading && local.events.isEmpty() -> Note(stringResource(R.string.performance_loading))
        local.error != null && local.events.isEmpty() -> Note(stringResource(R.string.performance_error, local.error))
        local.events.isEmpty() -> Note(stringResource(R.string.timeline_empty))
        else -> EventTimeline(local.events, kept = state.storage?.keptOrNull, names = local.names)
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
}

@Composable
private fun SourceRow(state: PerformanceUiState, reload: FocusRequester, onReload: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        val source = when {
            !state.hasLog -> ""
            state.local.fromRoot -> stringResource(R.string.performance_source_root)
            else -> stringResource(R.string.performance_source_status, state.activeFolder.orEmpty(), state.statusFile)
        }
        Text(source, style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textTertiary, modifier = Modifier.weight(1f))
        ThorButton(
            stringResource(R.string.action_reload),
            onReload,
            Modifier.testTag(PerformanceTags.RELOAD),
            enabled = !state.local.loading,
            focusRequester = reload,
        )
    }
}

@Composable
private fun SessionPicker(sessions: List<ScriptSession>, selected: Int, upTo: FocusRequester?, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
    ) {
        sessions.forEachIndexed { index, session ->
            val version = session.start?.version ?: stringResource(R.string.value_unknown)
            ChoiceChip(
                label = stringResource(R.string.session_chip, formatDateTime(session.firstTime), version),
                selected = index == selected,
                onClick = { onSelect(index) },
                modifier = Modifier
                    .testTag(PerformanceTags.session(index))
                    .focusProperties { upTo?.let { up = it } },
            )
        }
    }
}

@Composable
fun SessionSummaryCard(session: ScriptSession, latest: Boolean, modifier: Modifier = Modifier) {
    val summary = session.summary
    val colors = ThorSmTheme.colors
    val none = stringResource(R.string.value_none)
    InfoCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Text(stringResource(R.string.summary_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary, modifier = Modifier.weight(1f))
            when {
                session.stopped -> StatusPill(stringResource(R.string.state_stopped), colors.textSecondary, Modifier.pillInRow())
                latest -> StatusPill(stringResource(R.string.summary_open), colors.ram, Modifier.pillInRow())
                else -> StatusPill(stringResource(R.string.summary_ended), colors.textSecondary, Modifier.pillInRow())
            }
        }
        session.start?.let { start ->
            InfoRow(
                stringResource(R.string.label_version),
                stringResource(R.string.summary_start_line, start.version, start.tuning ?: none, plusLabel(start.plus)),
            )
        }
        InfoRow(stringResource(R.string.summary_duration), formatDuration(summary.duration))
        InfoRow(stringResource(R.string.summary_drops), stringResource(R.string.summary_drops_value, summary.dropCount, formatKb(summary.freedKb)))
        InfoRow(stringResource(R.string.summary_min_free), summary.minFreeKb?.let { formatKb(it) } ?: none, valueColor = colors.ram)
        InfoRow(stringResource(R.string.summary_peak_psi), summary.peakPsiFull10?.let { psi(it) } ?: none, valueColor = colors.pressure)
        InfoRow(
            stringResource(R.string.summary_blocks),
            stringResource(R.string.summary_blocks_value, summary.blocksOnlined, summary.blocksMoved, summary.blocksRestored),
            valueColor = colors.plus,
        )
    }
}

@Composable
private fun plusLabel(plus: Boolean?): String = when (plus) {
    true -> stringResource(R.string.mode_plus)
    false -> stringResource(R.string.mode_basic)
    null -> stringResource(R.string.value_unknown)
}

private fun psi(value: Double): String = String.format(Locale.getDefault(), PSI_FORMAT, value)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionCharts(session: ScriptSession) {
    val colors = ThorSmTheme.colors
    val data = rememberChartData(session)
    val markers = chartMarkers(session.events)
    val unlabeled = markers.map { it.copy(label = null) }
    val zero = stringResource(R.string.chart_zero)
    val window = stringResource(R.string.chart_window, formatTime(session.firstTime), formatTime(session.lastTime))

    // One card per chart, so the D-pad stops on each instead of jumping past one card taller than the screen.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(window, style = ThorSmTheme.type.caption, color = colors.textTertiary)
        ChartLegend()
    }
    InfoCard(Modifier.testTag(PerformanceTags.CHART_FREE)) {
        TimeSeriesChart(
            title = stringResource(R.string.chart_free),
            points = data.free,
            color = colors.ram,
            xRange = data.range,
            maxLabel = formatKb(data.free.maxKb()),
            minLabel = zero,
            description = stringResource(R.string.chart_free_description, formatKb(data.free.minKb()), formatKb(data.free.maxKb())),
            markers = markers,
        )
    }
    InfoCard(Modifier.testTag(PerformanceTags.CHART_CACHE)) {
        TimeSeriesChart(
            title = stringResource(R.string.chart_cache),
            points = data.cache,
            color = colors.cache,
            xRange = data.range,
            maxLabel = formatKb(data.cache.maxKb()),
            minLabel = zero,
            description = stringResource(R.string.chart_cache_description, formatKb(data.cache.maxKb())),
            markers = unlabeled,
        )
    }
    InfoCard(Modifier.testTag(PerformanceTags.CHART_PSI)) {
        TimeSeriesChart(
            title = stringResource(R.string.chart_psi),
            points = data.psi,
            color = colors.pressure,
            xRange = data.range,
            maxLabel = psi(data.psi.maxOfOrNull { it.y.toDouble() } ?: 0.0),
            minLabel = zero,
            description = stringResource(R.string.chart_psi_description, psi(data.psi.maxOfOrNull { it.y.toDouble() } ?: 0.0)),
            markers = unlabeled,
        )
    }
    if (data.normalFree.isNotEmpty()) {
        InfoCard(Modifier.testTag(PerformanceTags.CHART_NORMAL_FREE)) {
            TimeSeriesChart(
                title = stringResource(R.string.chart_normal_free),
                points = data.normalFree,
                color = colors.normalFree,
                xRange = data.range,
                maxLabel = formatKb(data.normalFree.maxKb()),
                minLabel = zero,
                description = stringResource(R.string.chart_normal_free_description, formatKb(data.normalFree.minKb())),
                markers = unlabeled,
            )
        }
    }
}

@Composable
private fun ChartLegend() {
    LegendItem(stringResource(R.string.legend_drop), ThorSmTheme.colors.drop)
    LegendItem(stringResource(R.string.legend_plus), ThorSmTheme.colors.plus)
    LegendItem(stringResource(R.string.legend_restore), ThorSmTheme.colors.cache)
}

@Composable
private fun LegendItem(label: String, color: Color) {
    StatusPill(label, color)
}

@Composable
private fun AppSessionsCard(apps: List<AppSession>) {
    if (apps.isEmpty()) return
    InfoCard(Modifier.testTag(PerformanceTags.APPS)) {
        Text(stringResource(R.string.apps_sessions_title), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        apps.forEach { app ->
            val end = app.end
            val value = if (end != null) {
                stringResource(R.string.app_session_closed, formatTime(app.start), formatTime(end), formatDuration(Duration.between(app.start, end)))
            } else {
                stringResource(R.string.app_session_open, formatTime(app.start))
            }
            InfoRow(stringResource(R.string.app_session_label, app.app, app.pid), value)
        }
    }
}

private fun List<ChartPoint>.maxKb(): Long = maxOfOrNull { it.y.toLong() } ?: 0L
private fun List<ChartPoint>.minKb(): Long = minOfOrNull { it.y.toLong() } ?: 0L

private const val PSI_FORMAT = "%.2f"

@ThemePreviews
@Composable
private fun SessionSummaryPreview() {
    PreviewSurface {
        val log = """
            12-07 11:04:41 start v8.3 16gb plus=1 zone=normal restore=1 uid=0 pid=28149 offline_blocks=15
            12-07 11:04:42 com.droiddeck.launcher started (pid 20243): onlined 15 blocks as Normal and 0 as Movable, moved 7 from Movable to Normal (0 refused), offline now 0
            12-07 11:05:42 hb free 7777688kB filecache 3222320kB psi_full10 0.00 stall 0ms drops 0 offline_blocks 0 normal_free 7684560kB io_some10 1.37
            12-07 11:06:32 drop(cache): free 2593824kB -> 6992640kB  filecache 6932740kB -> 2506564kB  psi_full10 0.20 normal_free 2589540kB
            12-07 11:07:42 hb free 6777688kB filecache 3022320kB psi_full10 0.05 stall 0ms drops 1 offline_blocks 0 normal_free 6684560kB io_some10 0.37
        """.trimIndent()
        val session = DropcacheLogParser(LocalDateTime.of(2026, 12, 8, 0, 0)).parse(log).sessions.first()
        SessionSummaryCard(session, latest = true)
    }
}
