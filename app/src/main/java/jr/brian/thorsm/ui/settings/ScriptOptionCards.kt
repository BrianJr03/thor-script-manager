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
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * On/Off for starting [scriptName] without its own menu window. Only shown when an installed version can
 * ([ScriptOptions.skipMenu]). Off by default.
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
