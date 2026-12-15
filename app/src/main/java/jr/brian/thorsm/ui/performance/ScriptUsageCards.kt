package jr.brian.thorsm.ui.performance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.script.ProcessSample
import jr.brian.thorsm.ui.components.ChartPoint
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.TimeSeriesChart
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.formatKb
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlin.math.roundToLong

/**
 * The script's own use: a card with its CPU and memory now, then one card per chart (CPU %, memory) over the last
 * [ScriptUsage.WINDOW_SECONDS], so the D-pad stops on each. [backupNote] explains the spikes for a script that backs up.
 */
@Composable
fun ScriptUsageCards(usage: ScriptUsage, scriptName: String, backupNote: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.lg)) {
        UsageSummaryCard(usage, scriptName, backupNote)
        if (usage.points.isNotEmpty()) UsageCharts(usage, scriptName)
    }
}

@Composable
private fun UsageSummaryCard(usage: ScriptUsage, scriptName: String, backupNote: Boolean) {
    val colors = ThorSmTheme.colors
    InfoCard(Modifier.fillMaxWidth().testTag(PerformanceTags.USAGE)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Text(stringResource(R.string.usage_title, scriptName), style = ThorSmTheme.type.subtitle, color = colors.textPrimary, modifier = Modifier.weight(1f))
            if (usage.loaded && !usage.failed) UsageStatePill(usage.running, Modifier.pillInRow())
        }
        when {
            !usage.loaded -> UsageNote(stringResource(R.string.usage_reading, scriptName))
            usage.failed -> UsageNote(stringResource(R.string.usage_no_root, scriptName))
            !usage.running -> UsageNote(stringResource(R.string.usage_not_running, scriptName))
            else -> UsageMetrics(usage)
        }
        if (backupNote) Text(stringResource(R.string.usage_backup_spike), style = ThorSmTheme.type.caption, color = colors.textTertiary)
    }
}

@Composable
private fun UsageStatePill(running: Boolean, modifier: Modifier = Modifier) {
    if (running) {
        StatusPill(stringResource(R.string.state_running), ThorSmTheme.colors.success, modifier)
    } else {
        StatusPill(stringResource(R.string.state_stopped), ThorSmTheme.colors.textSecondary, modifier)
    }
}

@Composable
private fun UsageNote(text: String) {
    Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
}

@Composable
private fun UsageMetrics(usage: ScriptUsage) {
    val colors = ThorSmTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.lg)) {
        val cpu = usage.cpuPercent?.let { stringResource(R.string.usage_cpu_value, it) } ?: stringResource(R.string.usage_waiting)
        UsageMetric(stringResource(R.string.usage_cpu), cpu, colors.cpu, Modifier.weight(1f))
        val memory = usage.rssKb?.let { formatKb(it) } ?: stringResource(R.string.usage_waiting)
        UsageMetric(stringResource(R.string.usage_memory), memory, colors.processMemory, Modifier.weight(1f))
    }
    val processes = pluralStringResource(R.plurals.usage_processes, usage.processes, usage.processes)
    Text(stringResource(R.string.usage_cpu_note, processes), style = ThorSmTheme.type.caption, color = colors.textTertiary)
}

@Composable
private fun UsageMetric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
        Text(value, style = ThorSmTheme.type.metric, color = color)
    }
}

@Composable
private fun UsageCharts(usage: ScriptUsage, scriptName: String) {
    val colors = ThorSmTheme.colors
    val newest = usage.points.last().x
    val range = (newest - ScriptUsage.WINDOW_SECONDS)..newest
    val cpu = usage.points.mapNotNull { p -> p.cpuPercent?.let { ChartPoint(p.x, it) } }
    val memory = usage.points.map { ChartPoint(it.x, it.rssKb.toFloat()) }
    val zero = stringResource(R.string.chart_zero)
    val cpuMax = stringResource(R.string.usage_cpu_value, cpu.maxOfOrNull { it.y } ?: 0f)
    val memoryMax = formatKb(memory.maxOfOrNull { it.y.roundToLong() } ?: 0L)
    InfoCard(Modifier.fillMaxWidth().testTag(PerformanceTags.CHART_CPU)) {
        TimeSeriesChart(
            title = stringResource(R.string.chart_usage_cpu),
            points = cpu,
            color = colors.cpu,
            xRange = range,
            maxLabel = cpuMax,
            minLabel = zero,
            description = stringResource(R.string.chart_usage_cpu_description, scriptName, cpuMax),
            maxGapSeconds = ScriptUsage.MAX_GAP_SECONDS,
        )
    }
    InfoCard(Modifier.fillMaxWidth().testTag(PerformanceTags.CHART_MEMORY)) {
        TimeSeriesChart(
            title = stringResource(R.string.chart_usage_memory),
            points = memory,
            color = colors.processMemory,
            xRange = range,
            maxLabel = memoryMax,
            minLabel = zero,
            description = stringResource(R.string.chart_usage_memory_description, scriptName, memoryMax),
            maxGapSeconds = ScriptUsage.MAX_GAP_SECONDS,
        )
    }
}

private const val PREVIEW_SCRIPT = "SaveScript"
private const val PREVIEW_PID = 4242
private const val PREVIEW_CPUS = 8
private const val PREVIEW_READINGS = 60
private const val PREVIEW_STEP_SECONDS = 3.0
private const val PREVIEW_BACKUP_START = 30
private const val PREVIEW_BACKUP_END = 40

/** A minute or so of readings at rest, then a backup (tar and gzip) for ten readings. */
private fun previewUsage(): ScriptUsage {
    var ticks = 0L
    return (0 until PREVIEW_READINGS).fold(ScriptUsage()) { usage, i ->
        val backup = i in PREVIEW_BACKUP_START until PREVIEW_BACKUP_END
        ticks += if (backup) 900L else 3L
        usage.next(
            ProcessSample(
                pid = PREVIEW_PID,
                running = true,
                cpus = PREVIEW_CPUS,
                clockTicks = ProcessSample.DEFAULT_CLOCK_TICKS,
                uptimeSeconds = 1_000 + i * PREVIEW_STEP_SECONDS,
                cpuTicks = ticks,
                rssKb = if (backup) 18_000L else 3_200L,
                processes = if (backup) 4 else 2,
            ),
        )
    }
}

@ThemePreviews
@Composable
private fun ScriptUsageCardsPreview() {
    PreviewSurface {
        ScriptUsageCards(previewUsage(), PREVIEW_SCRIPT, backupNote = true)
    }
}

@ThemePreviews
@Composable
private fun ScriptUsageNotRunningPreview() {
    PreviewSurface {
        ScriptUsageCards(ScriptUsage(loaded = true, running = false), PREVIEW_SCRIPT, backupNote = true)
    }
}
