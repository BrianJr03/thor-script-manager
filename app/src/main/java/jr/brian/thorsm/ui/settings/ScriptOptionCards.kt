package jr.brian.thorsm.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.conf.PcBackupValues
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.focus.rightFocusTrap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * On/Off for starting [scriptName] without its own menu window. Only shown when an installed version can
 * ([ScriptOptions.skipMenu]). On by default.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartWithoutMenuCard(scriptName: String, enabled: Boolean, onSet: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_start_without_menu), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_start_without_menu_body, scriptName), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ChoiceChip(stringResource(R.string.value_on), enabled, { onSet(true) }, Modifier.testTag(SettingsTags.startWithoutMenu(true)))
            ChoiceChip(stringResource(R.string.value_off), !enabled, { onSet(false) }, Modifier.testTag(SettingsTags.startWithoutMenu(false)))
        }
    }
}

@ThemePreviews
@Composable
private fun StartWithoutMenuCardPreview() {
    PreviewSurface { StartWithoutMenuCard(AynRamScriptProfile.name, enabled = false, onSet = {}) }
}

/**
 * On/Off for [scriptName]'s own notification, as [option]'s version folder has it in its settings file. Only shown when
 * that version has the setting ([ScriptOptions.notification]). Applies on the next start.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationCard(scriptName: String, option: NotificationOption, onSet: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_notification), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(
            stringResource(R.string.settings_notification_body, scriptName, option.folder),
            style = ThorSmTheme.type.body,
            color = colors.textSecondary,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ChoiceChip(stringResource(R.string.value_on), option.on, { onSet(true) }, Modifier.testTag(SettingsTags.notification(true)))
            ChoiceChip(stringResource(R.string.value_off), !option.on, { onSet(false) }, Modifier.testTag(SettingsTags.notification(false)))
        }
        option.error?.let { Text(it.resolve(), style = ThorSmTheme.type.body, color = colors.danger) }
    }
}

@ThemePreviews
@Composable
private fun NotificationCardPreview() {
    PreviewSurface { NotificationCard(AynRamScriptProfile.name, NotificationOption("8.8-auto", on = true), onSet = {}) }
}

/**
 * PC save backups for [scriptName], as [option]'s version folder has them in its settings file: each game's size limit
 * and whether games with Steam Cloud are backed up. Only shown when that version has the settings
 * ([ScriptOptions.pcBackup]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PcBackupCard(
    scriptName: String,
    option: PcBackupOption,
    onSetSizeMb: (Int) -> Unit,
    onSetSteamCloud: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_pc_backup), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(
            stringResource(R.string.settings_pc_backup_body, scriptName, option.folder),
            style = ThorSmTheme.type.body,
            color = colors.textSecondary,
        )
        PcSettingLabel(stringResource(R.string.settings_pc_size_cap), stringResource(R.string.settings_pc_size_cap_body))
        FlowRow(
            Modifier.rightFocusTrap(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            option.sizeChoicesMb.forEach { mb ->
                ChoiceChip(
                    if (mb == PcBackupValues.NO_LIMIT) {
                        stringResource(R.string.settings_pc_size_no_limit)
                    } else {
                        stringResource(R.string.settings_pc_size_value, mb)
                    },
                    option.sizeMb == mb,
                    { onSetSizeMb(mb) },
                    Modifier.testTag(SettingsTags.pcSizeMb(mb)),
                )
            }
        }
        PcSettingLabel(stringResource(R.string.settings_pc_steam_cloud), stringResource(R.string.settings_pc_steam_cloud_body))
        FlowRow(
            Modifier.rightFocusTrap(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            ChoiceChip(stringResource(R.string.value_on), option.steamCloud, { onSetSteamCloud(true) }, Modifier.testTag(SettingsTags.pcSteamCloud(true)))
            ChoiceChip(stringResource(R.string.value_off), !option.steamCloud, { onSetSteamCloud(false) }, Modifier.testTag(SettingsTags.pcSteamCloud(false)))
        }
        option.error?.let { Text(it.resolve(), style = ThorSmTheme.type.body, color = colors.danger) }
    }
}

/**
 * How many backups [scriptName] keeps of each app, as [option]'s version folder has it in its settings file. Older ones
 * are deleted after each new backup. Only shown when that version has app backups ([ScriptOptions.appKeep]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppKeepCard(scriptName: String, option: AppKeepOption, onSet: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_app_keep), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_app_keep_body, scriptName, option.folder), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(
            Modifier.rightFocusTrap(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            option.choices.forEach { count ->
                ChoiceChip(count.toString(), option.count == count, { onSet(count) }, Modifier.testTag(SettingsTags.appKeep(count)))
            }
        }
        option.error?.let { Text(it.resolve(), style = ThorSmTheme.type.body, color = colors.danger) }
    }
}

@ThemePreviews
@Composable
private fun AppKeepCardPreview() {
    val spec = requireNotNull(SaveScriptProfile.appBackups)
    PreviewSurface { AppKeepCard(SaveScriptProfile.name, AppKeepOption.of("v0.1.8", spec.keepChoices, spec.defaultKeep), onSet = {}) }
}

@Composable
private fun PcSettingLabel(title: String, body: String) {
    val colors = ThorSmTheme.colors
    Text(title, style = ThorSmTheme.type.label, color = colors.textPrimary)
    Text(body, style = ThorSmTheme.type.body, color = colors.textSecondary)
}

@ThemePreviews
@Composable
private fun PcBackupCardPreview() {
    val spec = requireNotNull(SaveScriptProfile.pcBackup)
    PreviewSurface {
        PcBackupCard(
            SaveScriptProfile.name,
            PcBackupOption("1.4.0", spec.sizeChoicesMb, spec.defaultSizeMb, steamCloud = true),
            onSetSizeMb = {},
            onSetSteamCloud = {},
        )
    }
}
