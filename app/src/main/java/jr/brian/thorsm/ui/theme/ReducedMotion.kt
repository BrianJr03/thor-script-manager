package jr.brian.thorsm.ui.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Reduced motion is on when the system's animator duration scale is 0 (Developer options or Remove animations). */
internal fun isReducedMotion(animatorDurationScale: Float): Boolean = animatorDurationScale == 0f

/** The system's animator duration scale right now; 1 when it was never set. */
internal fun ContentResolver.animatorDurationScale(): Float =
    Settings.Global.getFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, DEFAULT_ANIMATOR_SCALE)

/**
 * Whether reduced motion is on, read live: it follows the system setting while the app is open (a ContentObserver on
 * the animator duration scale), so pulses and springs stop as soon as animations are turned off.
 */
@Composable
internal fun rememberReducedMotion(): State<Boolean> {
    val resolver = LocalContext.current.contentResolver
    val reduced = remember(resolver) { mutableStateOf(isReducedMotion(resolver.animatorDurationScale())) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced.value = isReducedMotion(resolver.animatorDurationScale())
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        // A change between the first read and the registration.
        reduced.value = isReducedMotion(resolver.animatorDurationScale())
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

private const val DEFAULT_ANIMATOR_SCALE = 1f
