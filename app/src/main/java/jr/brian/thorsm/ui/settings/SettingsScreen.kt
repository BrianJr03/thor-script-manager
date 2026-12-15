package jr.brian.thorsm.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.settings.AppSettings
import jr.brian.thorsm.data.update.AppUpdateState
import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.data.settings.StartMode
import jr.brian.thorsm.domain.StartModes
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.onboarding.TourSpot
import jr.brian.thorsm.ui.onboarding.tourTarget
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
    hasSecondDisplay: Boolean,
    updateState: AppUpdateState,
    canInstallUpdates: Boolean,
    onUpdateIntent: (AppUpdateIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    onReplayTour: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val snapshot = state.snapshot
    // Every card spans the pane's full width, so they line up whatever their content.
    val card = Modifier.fillMaxWidth()
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SectionHeader(stringResource(R.string.settings_title))
        if (snapshot.profile.variants.isNotEmpty()) {
            DefaultPackageCard(state.settings.defaultPackage, { onIntent(SettingsIntent.SetDefaultPackage(it)) }, card)
        }
        val startModes = StartModes.choices(snapshot.profile)
        if (startModes.isNotEmpty()) {
            StartModeCard(snapshot.profile.name, startModes, state.settings.startMode, { onIntent(SettingsIntent.SetStartMode(it)) }, card)
        }
        if (state.options.skipMenu) {
            StartWithoutMenuCard(
                snapshot.profile.name,
                state.settings.startWithoutMenu,
                { onIntent(SettingsIntent.SetStartWithoutMenu(it)) },
                card,
            )
        }
        state.options.notification?.let { option ->
            NotificationCard(snapshot.profile.name, option, { onIntent(SettingsIntent.SetNotification(it)) }, card)
        }
        state.options.pcBackup?.let { option ->
            PcBackupCard(
                snapshot.profile.name,
                option,
                { onIntent(SettingsIntent.SetPcSizeMb(it)) },
                { onIntent(SettingsIntent.SetPcSteamCloud(it)) },
                card,
            )
        }
        state.options.appKeep?.let { option ->
            AppKeepCard(snapshot.profile.name, option, { onIntent(SettingsIntent.SetAppKeep(it)) }, card)
        }
        state.options.config?.let { option ->
            ConfigCard(snapshot.profile.name, option, { key, value -> onIntent(SettingsIntent.SetConfKey(key, value)) }, card)
        }
        ControlsCard(card) {
            Text(stringResource(R.string.settings_live_poll), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                AppSettings.LIVE_POLL_CHOICES.forEach { seconds ->
                    ChoiceChip(
                        stringResource(R.string.settings_live_poll_value, seconds),
                        state.settings.livePollSeconds == seconds,
                        { onIntent(SettingsIntent.SetLivePoll(seconds)) },
                        Modifier.testTag(SettingsTags.livePoll(seconds)),
                    )
                }
            }
        }
        if (hasSecondDisplay) SecondDisplayCard(state.settings.useSecondDisplay, { onIntent(SettingsIntent.SetSecondDisplay(it)) }, card)
        ReleaseAlertsSetting(snapshot.profile.name, state.settings.releaseAlerts, { onIntent(SettingsIntent.SetReleaseAlerts(it)) }, card)
        RestartIfStoppedCard(snapshot.profile.name, state.settings.restartIfStopped, { onIntent(SettingsIntent.SetRestartIfStopped(it)) }, card)
        ControlsCard(card) {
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
                ThorButton(
                    stringResource(R.string.storage_grant),
                    onOpenAllFilesSettings,
                    Modifier.testTag(SettingsTags.GRANT_STORAGE),
                    kind = ButtonKind.Primary,
                )
            }
            InfoRow(stringResource(R.string.settings_install_folder), state.installRoot)
            ThorButton(stringResource(R.string.action_refresh), { onIntent(SettingsIntent.Refresh) }, Modifier.testTag(SettingsTags.REFRESH))
        }
        AppUpdateCard(updateState, canInstallUpdates, onUpdateIntent, card)
        TourCard(onReplayTour, card)
        InfoCard(card, focusable = false) {
            Text(stringResource(R.string.settings_about), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            Text(
                stringResource(R.string.settings_about_body, snapshot.profile.name, snapshot.profile.repo),
                style = ThorSmTheme.type.body,
                color = colors.textSecondary,
            )
        }
    }
}

/** Which package the install dialog selects first. Only for a script whose releases come in several packages. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DefaultPackageCard(selected: DefaultPackage, onSelect: (DefaultPackage) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_default_package), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_default_package_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            DefaultPackage.entries.forEach { choice ->
                ChoiceChip(stringResource(choice.labelRes), selected == choice, { onSelect(choice) }, Modifier.testTag(SettingsTags.defaultPackage(choice)))
            }
        }
    }
}

@ThemePreviews
@Composable
private fun DefaultPackageCardPreview() {
    PreviewSurface { DefaultPackageCard(DefaultPackage.AUTO, onSelect = {}) }
}

/**
 * Which of [choices] the one Start button runs [scriptName] in. Only for a script with more than one mode
 * ([StartModes.choices]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartModeCard(
    scriptName: String,
    choices: List<StartMode>,
    selected: StartMode,
    onSelect: (StartMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_start_mode), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_start_mode_body, scriptName), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            choices.forEach { choice ->
                ChoiceChip(stringResource(choice.labelRes), selected == choice, { onSelect(choice) }, Modifier.testTag(SettingsTags.startMode(choice)))
            }
        }
    }
}

@ThemePreviews
@Composable
private fun StartModeCardPreview() {
    PreviewSurface { StartModeCard(AynRamScriptProfile.name, StartMode.entries, StartMode.PLUS, onSelect = {}) }
}

/** Turns the bottom display on or off for ThorSM. Off, the bottom screen is left to other apps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecondDisplayCard(enabled: Boolean, onSet: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_second_display), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_second_display_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ChoiceChip(stringResource(R.string.value_on), enabled, { onSet(true) }, Modifier.testTag(SettingsTags.secondDisplay(true)))
            ChoiceChip(stringResource(R.string.value_off), !enabled, { onSet(false) }, Modifier.testTag(SettingsTags.secondDisplay(false)))
        }
    }
}

@ThemePreviews
@Composable
private fun SecondDisplayCardPreview() {
    PreviewSurface { SecondDisplayCard(enabled = true, onSet = {}) }
}

/**
 * On/Off for starting [scriptName] again when the status check finds it stopped unexpectedly (at most once every 5
 * minutes). Off by default.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RestartIfStoppedCard(scriptName: String, enabled: Boolean, onSet: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_restart_if_stopped), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_restart_if_stopped_body, scriptName), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ChoiceChip(stringResource(R.string.value_on), enabled, { onSet(true) }, Modifier.testTag(SettingsTags.restartIfStopped(true)))
            ChoiceChip(stringResource(R.string.value_off), !enabled, { onSet(false) }, Modifier.testTag(SettingsTags.restartIfStopped(false)))
        }
    }
}

@ThemePreviews
@Composable
private fun RestartIfStoppedCardPreview() {
    PreviewSurface { RestartIfStoppedCard(SaveScriptProfile.name, enabled = false, onSet = {}) }
}

/** Replay tour: the onboarding tour again, from its first step. The tour lights this card on its last step. */
@Composable
fun TourCard(onReplay: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier.tourTarget(TourSpot.REPLAY_TOUR, scrollTo = true)) {
        Text(stringResource(R.string.settings_tour), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_tour_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
        ThorButton(stringResource(R.string.settings_replay_tour), onReplay, Modifier.testTag(SettingsTags.REPLAY_TOUR))
    }
}

@ThemePreviews
@Composable
private fun TourCardPreview() {
    PreviewSurface { TourCard(onReplay = {}) }
}

@ThemePreviews
@Composable
private fun SettingsScreenPreview() {
    PreviewSurface {
        SettingsScreen(
            SettingsUiState(
                snapshot = PreviewData.snapshot,
                installRoot = "/storage/emulated/0/Download/AynRamScript",
                options = ScriptOptions(skipMenu = true, notification = NotificationOption("8.8-auto", on = true)),
            ),
            onIntent = {},
            onOpenAllFilesSettings = {},
            hasSecondDisplay = true,
            updateState = AppUpdateState(),
            canInstallUpdates = true,
            onUpdateIntent = {},
            onLeaveLeft = {},
            onReplayTour = {},
        )
    }
}
