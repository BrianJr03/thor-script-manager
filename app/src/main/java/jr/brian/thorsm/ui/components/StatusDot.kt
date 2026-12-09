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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Whether a script runs: green while it runs, gray when it's stopped, amber while that isn't known or when it
 * [stoppedUnexpectedly]. Decorative: the row it sits in reads the state out ([runningLabel]).
 */
@Composable
fun StatusDot(running: Boolean?, modifier: Modifier = Modifier, stoppedUnexpectedly: Boolean = false) {
    Box(
        modifier
            .size(ThorSmTheme.spacing.sm)
            .clip(ThorSmTheme.shapes.pill)
            .background(statusColor(running, stoppedUnexpectedly)),
    )
}

@Composable
private fun statusColor(running: Boolean?, stoppedUnexpectedly: Boolean): Color = when {
    stoppedUnexpectedly -> ThorSmTheme.colors.warning
    running == true -> ThorSmTheme.colors.success
    running == false -> ThorSmTheme.colors.textTertiary
    else -> ThorSmTheme.colors.warning
}

/** Running, Stopped, Stopped unexpectedly, or State unknown while it isn't known. */
@Composable
fun runningLabel(running: Boolean?, stoppedUnexpectedly: Boolean = false): String = stringResource(
    when {
        stoppedUnexpectedly -> R.string.state_stopped_unexpectedly
        running == true -> R.string.state_running
        running == false -> R.string.state_stopped
        else -> R.string.state_unknown
    },
)

/**
 * "+N running" behind a green dot: how many scripts besides the one shown are running. Shows nothing at 0. Decorative:
 * the control it sits in reads the count out ([othersRunningDescription]).
 */
@Composable
fun OthersRunning(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(running = true)
        Text(
            pluralStringResource(R.plurals.others_running, count, count),
            style = ThorSmTheme.type.label,
            color = ThorSmTheme.colors.success,
            maxLines = 1,
        )
    }
}

/** "1 other script running", for a control's content description; null at 0. */
@Composable
fun othersRunningDescription(count: Int): String? =
    if (count > 0) pluralStringResource(R.plurals.others_running_description, count, count) else null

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
            Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                StatusDot(running = false, stoppedUnexpectedly = true)
                Text(runningLabel(running = false, stoppedUnexpectedly = true), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textPrimary)
            }
        }
    }
}

@ThemePreviews
@Composable
private fun OthersRunningPreview() {
    PreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.lg)) {
            OthersRunning(1)
            OthersRunning(2)
        }
    }
}
