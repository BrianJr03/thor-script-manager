package jr.brian.thorsm.ui.tools.sync

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import jr.brian.thorsm.ui.components.notificationsAllowed
import jr.brian.thorsm.ui.components.openNotificationSettings
import jr.brian.thorsm.ui.components.rememberNotificationsAllowed

/**
 * SaveScript's sync messages are toasts, and Android 13+ hides an app's toasts while its notifications are off.
 * [onIntent] passes each intent on and asks for the permission on Link or Resume; [allowed] is re-checked on resume.
 */
class SyncNotifications(
    val allowed: Boolean,
    val onIntent: (SyncIntent) -> Unit,
    val onOpenSettings: () -> Unit,
)

/** Link or Resume: the user wants this game to sync, so its messages should be able to show. */
fun asksForNotifications(intent: SyncIntent): Boolean =
    intent is SyncIntent.Link || (intent is SyncIntent.SetPaused && !intent.paused)

/** Ask at most once per visit, and only while notifications are off. Linking goes on whatever the answer. */
fun shouldAskForNotifications(intent: SyncIntent, allowed: Boolean, askedAlready: Boolean): Boolean =
    !allowed && !askedAlready && asksForNotifications(intent)

/** The Linked games card warns once there's a linked game whose messages Android would hide. */
fun showNotificationsOff(state: SyncUiState, allowed: Boolean): Boolean =
    !allowed && state.supported == true && state.groups.isNotEmpty()

@Composable
fun rememberSyncNotifications(onIntent: (SyncIntent) -> Unit): SyncNotifications {
    val context = LocalContext.current
    var allowed by rememberNotificationsAllowed()
    var asked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = notificationsAllowed(context)
    }
    val forward by rememberUpdatedState(onIntent)
    return SyncNotifications(
        allowed = allowed,
        onIntent = { intent ->
            forward(intent)
            if (shouldAskForNotifications(intent, allowed, asked)) {
                asked = true
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onOpenSettings = { openNotificationSettings(context) },
    )
}
