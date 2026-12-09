package jr.brian.thorsm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * A script stopped unexpectedly (its status file says it runs, but its process is gone): what happened, and Start
 * again, which runs the same start as last time. [scriptName] names the script where a screen lists several (Browse).
 * [compact] leaves the explanation out, for the bottom screen. Only Start again takes focus.
 */
@Composable
fun StoppedUnexpectedlyCard(
    onStartAgain: () -> Unit,
    modifier: Modifier = Modifier,
    scriptName: String? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            StatusDot(running = false, stoppedUnexpectedly = true)
            Text(stringResource(R.string.state_stopped_unexpectedly), style = ThorSmTheme.type.subtitle, color = colors.warning)
        }
        if (!compact) {
            val body = scriptName?.let { stringResource(R.string.stopped_unexpectedly_body_named, it) }
                ?: stringResource(R.string.stopped_unexpectedly_body)
            Text(body, style = ThorSmTheme.type.body, color = colors.textSecondary)
        }
        ThorButton(
            stringResource(R.string.action_start_again),
            onStartAgain,
            kind = ButtonKind.Primary,
            enabled = enabled,
            icon = Icons.Filled.PlayArrow,
        )
    }
}

@ThemePreviews
@Composable
private fun StoppedUnexpectedlyCardPreview() {
    PreviewSurface { StoppedUnexpectedlyCard(onStartAgain = {}) }
}

@ThemePreviews
@Composable
private fun StoppedUnexpectedlyCardNamedPreview() {
    PreviewSurface { StoppedUnexpectedlyCard(onStartAgain = {}, scriptName = "SaveScript") }
}

@ThemePreviews
@Composable
private fun StoppedUnexpectedlyCardCompactPreview() {
    PreviewSurface { StoppedUnexpectedlyCard(onStartAgain = {}, compact = true, enabled = false) }
}
