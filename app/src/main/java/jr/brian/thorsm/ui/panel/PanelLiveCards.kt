package jr.brian.thorsm.ui.panel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.data.profile.ProfileCapabilities
import jr.brian.thorsm.data.script.ProcessSample
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.Sparkline
import jr.brian.thorsm.ui.formatKb
import jr.brian.thorsm.ui.performance.ScriptUsage
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** The live card above the panel's buttons, by what the shown script can show. */
enum class PanelLiveCard {
    /** The device's free and cached memory: a script tuned to the device's RAM (AynRamScript). */
    MEMORY,

    /** The script's own CPU and memory: a script whose process ThorSM can read, without the memory card (SaveScript). */
    SCRIPT_USE,
    NONE,
}

/** Which live card the panel shows for a script with these capabilities. */
fun ProfileCapabilities.panelLiveCard(): PanelLiveCard = when {
    liveMemory -> PanelLiveCard.MEMORY
    processStats -> PanelLiveCard.SCRIPT_USE
    else -> PanelLiveCard.NONE
}

/**
 * The [card] the shown script has, sliding in and out as the shown script changes. Its gap to the buttons goes with
 * it. [usage] is null until the script use card's readings are collected.
 */
@Composable
fun ColumnScope.PanelLiveCards(card: PanelLiveCard, memory: List<MemInfo>, usage: ScriptUsage?, scriptName: String) {
    PanelLiveSlot(card == PanelLiveCard.MEMORY) {
        MemoryCard(memory, Modifier.padding(bottom = ThorSmTheme.spacing.lg))
    }
    PanelLiveSlot(card == PanelLiveCard.SCRIPT_USE) {
        ScriptUseCard(usage ?: ScriptUsage(), scriptName, Modifier.padding(bottom = ThorSmTheme.spacing.lg))
    }
}

@Composable
private fun ColumnScope.PanelLiveSlot(visible: Boolean, content: @Composable () -> Unit) {
    val motion = ThorSmTheme.motion
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(motion.standard()) + fadeIn(motion.standard()),
        exit = shrinkVertically(motion.standard()) + fadeOut(motion.standard()),
    ) {
        content()
    }
}

@Composable
private fun MemoryCard(memory: List<MemInfo>, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val latest = memory.lastOrNull()
    InfoCard(modifier.widthIn(max = spacing.panelGraphMaxWidth).fillMaxWidth().testTag(PanelTags.MEMORY)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
            PanelMetric(stringResource(R.string.live_free), latest?.let { formatKb(it.freeKb) }, colors.ram, Modifier.weight(1f))
            PanelMetric(stringResource(R.string.live_cached), latest?.let { formatKb(it.cachedKb) }, colors.cache, Modifier.weight(1f))
        }
        val sparkModifier = Modifier.fillMaxWidth().height(spacing.sparklineHeight)
        Sparkline(memory.map { it.freeKb.toFloat() }, colors.ram, stringResource(R.string.live_free_trend), sparkModifier)
        Sparkline(memory.map { it.cachedKb.toFloat() }, colors.cache, stringResource(R.string.live_cached_trend), sparkModifier)
    }
}

/** The script's CPU and memory now with a sparkline each, or why there are none (not running, no root). */
@Composable
fun ScriptUseCard(usage: ScriptUsage, scriptName: String, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    InfoCard(modifier.widthIn(max = spacing.panelGraphMaxWidth).fillMaxWidth().testTag(PanelTags.SCRIPT_USE)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
            val cpu = usage.cpuPercent?.let { stringResource(R.string.usage_cpu_value, it) }
            PanelMetric(stringResource(R.string.usage_cpu), cpu, colors.cpu, Modifier.weight(1f))
            PanelMetric(stringResource(R.string.usage_memory), usage.rssKb?.let { formatKb(it) }, colors.processMemory, Modifier.weight(1f))
        }
        when {
            !usage.loaded -> ScriptUseNote(stringResource(R.string.usage_reading, scriptName))
            usage.failed -> ScriptUseNote(stringResource(R.string.panel_usage_no_root))
            !usage.running -> ScriptUseNote(stringResource(R.string.panel_usage_not_running, scriptName))
        }
        val sparkModifier = Modifier.fillMaxWidth().height(spacing.sparklineHeight)
        val cpu = usage.points.mapNotNull { it.cpuPercent }
        Sparkline(cpu, colors.cpu, stringResource(R.string.panel_usage_cpu_trend, scriptName), sparkModifier)
        Sparkline(usage.points.map { it.rssKb.toFloat() }, colors.processMemory, stringResource(R.string.panel_usage_memory_trend, scriptName), sparkModifier)
    }
}

@Composable
private fun ScriptUseNote(text: String) {
    Text(text, style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
}

@Composable
private fun PanelMetric(label: String, value: String?, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
        Text(value ?: stringResource(R.string.value_none), style = ThorSmTheme.type.metric, color = color)
    }
}

private const val PREVIEW_SCRIPT = "SaveScript"
private const val PREVIEW_PID = 4242
private const val PREVIEW_CPUS = 8
private const val PREVIEW_READINGS = 40
private const val PREVIEW_STEP_SECONDS = 3.0
private val PREVIEW_BACKUP = 20 until 28

/** Readings at rest, then a backup for a few readings. */
private fun previewUsage(): ScriptUsage {
    var ticks = 0L
    return (0 until PREVIEW_READINGS).fold(ScriptUsage()) { usage, i ->
        val backup = i in PREVIEW_BACKUP
        ticks += if (backup) 900L else 3L
        val rss = if (backup) 18_000L else 3_200L
        usage.next(
            ProcessSample(PREVIEW_PID, true, PREVIEW_CPUS, ProcessSample.DEFAULT_CLOCK_TICKS, i * PREVIEW_STEP_SECONDS, ticks, rss, if (backup) 4 else 2),
        )
    }
}

@ThemePreviews
@Composable
private fun ScriptUseCardPreview() {
    PreviewSurface {
        ScriptUseCard(previewUsage(), PREVIEW_SCRIPT)
    }
}

@ThemePreviews
@Composable
private fun ScriptUseCardNotRunningPreview() {
    PreviewSurface {
        ScriptUseCard(ScriptUsage(loaded = true, running = false), PREVIEW_SCRIPT)
    }
}
