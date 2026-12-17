package jr.brian.thorsm.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.notificationsAllowed
import jr.brian.thorsm.ui.components.openNotificationSettings
import jr.brian.thorsm.ui.components.rememberNotificationsAllowed
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * [ReleaseAlertsCard] with Android's notification permission: On asks for it first, and the card says when
 * notifications are blocked (checked again whenever ThorSM comes back, e.g. from Android's settings).
 */
@Composable
fun ReleaseAlertsSetting(scriptName: String, enabled: Boolean, onSet: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var allowed by rememberNotificationsAllowed()
    // Once denied, Android stops asking: the request returns at once and only its settings can allow it.
    var denied by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = notificationsAllowed(context)
        denied = !granted
        if (granted) onSet(true)
    }
    ReleaseAlertsCard(
        scriptName = scriptName,
        enabled = enabled,
        blocked = (enabled || denied) && !allowed,
        onSet = { on ->
            if (on && !allowed) request.launch(Manifest.permission.POST_NOTIFICATIONS) else onSet(on)
        },
        onOpenNotificationSettings = { openNotificationSettings(context) },
        modifier = modifier,
    )
}

/** On/Off for new release notifications for [scriptName], the script Settings shows. [blocked]: Android won't show them until allowed in its settings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReleaseAlertsCard(
    scriptName: String,
    enabled: Boolean,
    blocked: Boolean,
    onSet: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_release_alerts), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_release_alerts_body, scriptName), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ChoiceChip(stringResource(R.string.value_on), enabled, { onSet(true) }, Modifier.testTag(SettingsTags.releaseAlerts(true)))
            ChoiceChip(stringResource(R.string.value_off), !enabled, { onSet(false) }, Modifier.testTag(SettingsTags.releaseAlerts(false)))
        }
        if (blocked) {
            Text(stringResource(R.string.settings_release_alerts_blocked), style = ThorSmTheme.type.body, color = colors.warning)
            ThorButton(
                stringResource(R.string.action_open_notification_settings),
                onOpenNotificationSettings,
                Modifier.testTag(SettingsTags.OPEN_NOTIFICATION_SETTINGS),
                kind = ButtonKind.Primary,
            )
        }
    }
}

@ThemePreviews
@Composable
private fun ReleaseAlertsCardPreview() {
    PreviewSurface { ReleaseAlertsCard(AynRamScriptProfile.name, enabled = true, blocked = false, onSet = {}, onOpenNotificationSettings = {}) }
}

@ThemePreviews
@Composable
private fun ReleaseAlertsCardBlockedPreview() {
    PreviewSurface { ReleaseAlertsCard(AynRamScriptProfile.name, enabled = true, blocked = true, onSet = {}, onOpenNotificationSettings = {}) }
}
