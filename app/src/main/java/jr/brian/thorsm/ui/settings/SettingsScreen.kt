package jr.brian.thorsm.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.settings.AppSettings
import jr.brian.thorsm.data.update.AppUpdateState
import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.update.AppUpdateCard
import jr.brian.thorsm.ui.update.AppUpdateIntent
import jr.brian.thorsm.ui.top.SectionPane

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
    onOpenAllFilesSettings: () -> Unit,
    updateState: AppUpdateState,
    canInstallUpdates: Boolean,
    onUpdateIntent: (AppUpdateIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val snapshot = state.snapshot
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SectionHeader(stringResource(R.string.settings_title))
        ControlsCard {
            Text(stringResource(R.string.settings_default_package), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            Text(stringResource(R.string.settings_default_package_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                DefaultPackage.entries.forEach { choice ->
                    ChoiceChip(stringResource(choice.labelRes), state.settings.defaultPackage == choice, { onIntent(SettingsIntent.SetDefaultPackage(choice)) })
                }
            }
        }
        ControlsCard {
            Text(stringResource(R.string.settings_live_poll), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                AppSettings.LIVE_POLL_CHOICES.forEach { seconds ->
                    ChoiceChip(
                        stringResource(R.string.settings_live_poll_value, seconds),
                        state.settings.livePollSeconds == seconds,
                        { onIntent(SettingsIntent.SetLivePoll(seconds)) },
                    )
                }
            }
        }
        ControlsCard {
            Text(stringResource(R.string.settings_access), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            InfoRow(
                stringResource(R.string.label_root_shell),
                stringResource(if (snapshot.rootAvailable == true) R.string.root_available else R.string.root_missing),
                valueColor = if (snapshot.rootAvailable == true) colors.success else colors.warning,
            )
            if (snapshot.rootAvailable != true) {
                Text(stringResource(R.string.settings_root_fallback), style = ThorSmTheme.type.body, color = colors.textSecondary)
                state.rootError?.let { Text(it, style = ThorSmTheme.type.mono, color = colors.textTertiary) }
            }
            InfoRow(
                stringResource(R.string.settings_storage),
                stringResource(if (snapshot.storageGranted) R.string.value_granted else R.string.value_not_granted),
                valueColor = if (snapshot.storageGranted) colors.success else colors.danger,
            )
            if (!snapshot.storageGranted) {
                ThorButton(stringResource(R.string.storage_grant), onOpenAllFilesSettings, kind = ButtonKind.Primary)
            }
            InfoRow(stringResource(R.string.settings_install_folder), state.installRoot)
            ThorButton(stringResource(R.string.action_refresh), { onIntent(SettingsIntent.Refresh) })
        }
        AppUpdateCard(updateState, canInstallUpdates, onUpdateIntent)
        InfoCard {
            Text(stringResource(R.string.settings_about), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            Text(stringResource(R.string.settings_about_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
        }
    }
}

@ThemePreviews
@Composable
private fun SettingsScreenPreview() {
    PreviewSurface {
        SettingsScreen(
            SettingsUiState(snapshot = PreviewData.snapshot, installRoot = "/storage/emulated/0/Download/AynRamScript"),
            onIntent = {},
            onOpenAllFilesSettings = {},
            updateState = AppUpdateState(),
            canInstallUpdates = true,
            onUpdateIntent = {},
            onLeaveLeft = {},
        )
    }
}
