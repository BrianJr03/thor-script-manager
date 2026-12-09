package jr.brian.thorsm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.domain.NotRunningYet
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * What [notice] means for the user: the old version keeps running, even after a reboot, until the new one starts; or,
 * with nothing running, only that the new one isn't running yet.
 */
@Composable
fun notRunningYetMessage(notice: NotRunningYet): String {
    val active = notice.activeFolder
    return if (active != null && notice.keepsOldRunning) {
        stringResource(R.string.start_new_body, notice.folder, active)
    } else {
        stringResource(R.string.start_new_body_simple, notice.folder)
    }
}

/**
 * An installed version newer than the active one isn't running yet: the message, Start for it, which the screen runs
 * through its usual start (the Replace warning, AynRamScript's window, the outcome), and Hide, which keeps the notice
 * away until a newer version is installed. [scriptName] names the script where a screen lists several (Browse). Coming
 * down into the card lands on Start; Right moves to Hide.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotRunningYetCard(
    notice: NotRunningYet,
    onStart: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
    scriptName: String? = null,
    enabled: Boolean = true,
) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.NewReleases, contentDescription = null, tint = colors.accent, modifier = Modifier.size(ThorSmTheme.spacing.xl))
            val title = scriptName?.let { stringResource(R.string.start_new_notice_title_named, it) }
                ?: stringResource(R.string.start_new_notice_title)
            Text(title, style = ThorSmTheme.type.subtitle, color = colors.accent)
        }
        Text(notRunningYetMessage(notice), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
        ) {
            ThorButton(
                stringResource(R.string.start_new_confirm, notice.folder),
                onStart,
                kind = ButtonKind.Primary,
                enabled = enabled,
                icon = Icons.Filled.PlayArrow,
            )
            ThorButton(stringResource(R.string.action_hide), onHide, icon = Icons.Filled.VisibilityOff)
        }
    }
}

private val PREVIEW_NOTICE = NotRunningYet("8.6-16gb", "8.6", "8.5-16gb", activeRuns = true, AynRamScriptCommands.START_PLUS)

@ThemePreviews
@Composable
private fun NotRunningYetCardPreview() {
    PreviewSurface { NotRunningYetCard(PREVIEW_NOTICE, onStart = {}, onHide = {}) }
}

@ThemePreviews
@Composable
private fun NotRunningYetCardStoppedPreview() {
    PreviewSurface { NotRunningYetCard(PREVIEW_NOTICE.copy(activeRuns = false), onStart = {}, onHide = {}, enabled = false) }
}

@ThemePreviews
@Composable
private fun NotRunningYetCardNamedPreview() {
    PreviewSurface {
        val notice = NotRunningYet(
            PreviewData.SAVESCRIPT_FOLDER, PreviewData.SAVESCRIPT_FOLDER, "v0.1.1", activeRuns = true, SaveScriptCommands.START,
        )
        NotRunningYetCard(notice, onStart = {}, onHide = {}, scriptName = PreviewData.SAVESCRIPT)
    }
}
