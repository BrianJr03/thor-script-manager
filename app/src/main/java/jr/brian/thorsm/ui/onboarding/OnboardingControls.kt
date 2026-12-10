package jr.brian.thorsm.ui.onboarding

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
// Aliased: the key events' `key` property (imported below) has the same name.
import androidx.compose.runtime.key as keyed
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/** What a key does while the tour is up. */
enum class OnboardingKey { NEXT, BACK, SKIP, SWALLOW, PASS }

/**
 * The tour's gamepad map: A (or D-pad Right, R1, center, Enter) next; B (or Back, D-pad Left, L1) back; Y skip. Every
 * other gamepad key (Up, Down, X, Start, Select, the triggers) is swallowed so nothing underneath moves; volume and
 * other system keys pass through.
 */
fun onboardingKeyOf(key: Key, nativeKeyCode: Int): OnboardingKey = when (key) {
    Key.ButtonA, Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionRight, Key.ButtonR1 -> OnboardingKey.NEXT
    Key.ButtonB, Key.Back, Key.Escape, Key.DirectionLeft, Key.ButtonL1 -> OnboardingKey.BACK
    Key.ButtonY -> OnboardingKey.SKIP
    Key.DirectionUp, Key.DirectionDown, Key.Tab, Key.PageUp, Key.PageDown -> OnboardingKey.SWALLOW
    else -> if (KeyEvent.isGamepadButton(nativeKeyCode)) OnboardingKey.SWALLOW else OnboardingKey.PASS
}

/**
 * The tour's gamepad controls ([onboardingKeyOf]), on a preview handler so they run before anything underneath. Put
 * it on a node that is, or holds, whatever has focus while the tour is up.
 *
 * Next acts on key down, like ThorSM's buttons (A activates on down), so the key up that follows the last step lands
 * on nothing. Back and Skip act on key up, like the system's Back, and only for a press whose key down the tour saw:
 * the key up of the A that started the tour, or of a B pressed before it, does nothing. Both halves of every press
 * are consumed, so one press does one thing and the screen's own Back handlers never see it.
 */
fun Modifier.onboardingControls(
    enabled: Boolean = true,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
): Modifier = if (!enabled) this else composed {
    // Keys whose down the tour saw, so their up may act.
    val pressed = remember { mutableSetOf<Key>() }
    onPreviewKeyEvent { e ->
        val action = onboardingKeyOf(e.key, e.nativeKeyEvent.keyCode)
        if (action == OnboardingKey.PASS) return@onPreviewKeyEvent false
        val down = e.type == KeyEventType.KeyDown
        val up = e.type == KeyEventType.KeyUp
        val first = e.nativeKeyEvent.repeatCount == 0
        if (down && first) pressed += e.key
        val sawDown = up && pressed.remove(e.key)
        when (action) {
            OnboardingKey.NEXT -> if (down && first) onNext()
            OnboardingKey.BACK -> if (sawDown) onBack()
            OnboardingKey.SKIP -> if (sawDown) onSkip()
            OnboardingKey.SWALLOW, OnboardingKey.PASS -> Unit
        }
        true
    }
}

/**
 * Newer Android can send Back through the back dispatcher (a gesture) rather than as a key event; this routes it to
 * [onBack]. Keyed on [generation] so it registers again, on top of handlers a step's section just added.
 */
@Composable
fun OnboardingBackHandler(generation: Any, enabled: Boolean = true, onBack: () -> Unit) {
    keyed(generation) {
        BackHandler(enabled) { onBack() }
    }
}
