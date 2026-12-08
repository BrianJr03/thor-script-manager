package jr.brian.thorsm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.ui.formatKb
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** Live /proc/meminfo: MemFree, MemAvailable and Cached now, with a sparkline of free and cached. */
@Composable
fun LiveMemoryStrip(samples: List<MemInfo>, modifier: Modifier = Modifier, compact: Boolean = false) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val latest = samples.lastOrNull()
    InfoCard(modifier) {
        Text(stringResource(R.string.live_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        if (latest == null) {
            Text(stringResource(R.string.live_waiting), style = ThorSmTheme.type.body, color = colors.textSecondary)
            return@InfoCard
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
            Metric(stringResource(R.string.live_free), formatKb(latest.freeKb), colors.ram, Modifier.weight(1f))
            if (!compact) Metric(stringResource(R.string.live_available), formatKb(latest.availableKb), colors.textPrimary, Modifier.weight(1f))
            Metric(stringResource(R.string.live_cached), formatKb(latest.cachedKb), colors.cache, Modifier.weight(1f))
        }
        val sparkModifier = Modifier.fillMaxWidth().height(spacing.sparklineHeight)
        Sparkline(samples.map { it.freeKb.toFloat() }, colors.ram, stringResource(R.string.live_free_trend), sparkModifier)
        Sparkline(samples.map { it.cachedKb.toFloat() }, colors.cache, stringResource(R.string.live_cached_trend), sparkModifier)
    }
}

@Composable
private fun Metric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
        Text(value, style = ThorSmTheme.type.metric, color = color)
    }
}

@ThemePreviews
@Composable
private fun LiveMemoryStripPreview() {
    PreviewSurface {
        val samples = (0 until 20).map { MemInfo(15_621_188, 3_000_000L + it * 40_000L, 9_000_000, 4_000_000L - it * 30_000L, it * 3_000L) }
        LiveMemoryStrip(samples)
    }
}
