package jr.brian.thorsm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Whether a script runs: green while it runs, gray when it's stopped, amber while that isn't known. Decorative: the
 * row it sits in reads the state out ([runningLabel]).
 */
@Composable
fun StatusDot(running: Boolean?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(ThorSmTheme.spacing.sm)
            .clip(ThorSmTheme.shapes.pill)
            .background(statusColor(running)),
    )
}

@Composable
private fun statusColor(running: Boolean?): Color = when (running) {
    true -> ThorSmTheme.colors.success
    false -> ThorSmTheme.colors.textTertiary
    null -> ThorSmTheme.colors.warning
}

/** Running, Stopped, or State unknown while it isn't known. */
@Composable
fun runningLabel(running: Boolean?): String = stringResource(
    when (running) {
        true -> R.string.state_running
        false -> R.string.state_stopped
        null -> R.string.state_unknown
    },
)

@ThemePreviews
@Composable
private fun StatusDotPreview() {
    PreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            listOf(true, false, null).forEach { running ->
                Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(running)
                    Text(runningLabel(running), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textPrimary)
                }
            }
        }
    }
}
