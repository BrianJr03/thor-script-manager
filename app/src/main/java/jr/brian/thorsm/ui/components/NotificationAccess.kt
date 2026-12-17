package jr.brian.thorsm.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import jr.brian.thorsm.core.AppLog

/** ThorSM may post notifications, which on Android 13+ also decides whether its toasts show. */
fun notificationsAllowed(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()

/** Opens ThorSM's page in Android's notification settings. */
fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    runCatching { context.startActivity(intent) }.onFailure { AppLog.w(TAG, it) { "cannot open notification settings" } }
}

/** [notificationsAllowed], checked again whenever ThorSM comes back (e.g. from Android's settings). */
@Composable
fun rememberNotificationsAllowed(): MutableState<Boolean> {
    val context = LocalContext.current
    val allowed = remember { mutableStateOf(notificationsAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        allowed.value = notificationsAllowed(context)
        onPauseOrDispose {}
    }
    return allowed
}

private const val TAG = "NotificationAccess"
