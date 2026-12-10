package jr.brian.thorsm.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.BuildConfig
import jr.brian.thorsm.R
import jr.brian.thorsm.data.update.AppUpdateState
import jr.brian.thorsm.data.update.UpdateStatus
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.settings.SettingsTags
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** Settings: the installed version, the last check's result, and buttons to check and update. */
@Composable
fun AppUpdateCard(state: AppUpdateState, canInstall: Boolean, onIntent: (AppUpdateIntent) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val status = state.status
    ControlsCard(modifier) {
        Text(stringResource(R.string.update_card_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        InfoRow(stringResource(R.string.settings_app_version), BuildConfig.VERSION_NAME)
        val (text, color) = when (status) {
            UpdateStatus.Idle -> stringResource(R.string.update_status_idle) to colors.textSecondary
            UpdateStatus.Checking -> stringResource(R.string.update_status_checking) to colors.textSecondary
            UpdateStatus.UpToDate -> stringResource(R.string.update_status_latest) to colors.success
            is UpdateStatus.Available -> stringResource(R.string.update_status_available, status.release.version) to colors.ram
            is UpdateStatus.Downloading -> stringResource(R.string.update_downloading) to colors.textSecondary
            is UpdateStatus.WaitingForInstaller -> stringResource(R.string.update_installer_body) to colors.textSecondary
            is UpdateStatus.Failed -> stringResource(R.string.update_status_failed, status.reason) to colors.danger
        }
        Text(text, style = ThorSmTheme.type.body, color = color)
        if (!canInstall) Text(stringResource(R.string.update_debug_note), style = ThorSmTheme.type.caption, color = colors.textTertiary)
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            ThorButton(
                stringResource(R.string.update_check),
                { onIntent(AppUpdateIntent.CheckNow) },
                Modifier.testTag(SettingsTags.CHECK_FOR_UPDATES),
                enabled = status != UpdateStatus.Checking && status !is UpdateStatus.Downloading,
            )
            if (status is UpdateStatus.Available && canInstall) {
                ThorButton(
                    stringResource(R.string.update_install, status.release.version),
                    { onIntent(AppUpdateIntent.Update) },
                    Modifier.testTag(SettingsTags.INSTALL_UPDATE),
                    kind = ButtonKind.Primary,
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun AppUpdateCardPreview() {
    PreviewSurface { AppUpdateCard(AppUpdateState(UpdateStatus.UpToDate), canInstall = true, onIntent = {}) }
}
