package jr.brian.thorsm.ui.focus

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/**
 * Touch activation without a second focus target. `clickable` adds its own focusable node, which would make the
 * D-pad stop twice on every control that already uses [focusControl]. Keeps the button role and click action for
 * accessibility services.
 */
fun Modifier.onTap(enabled: Boolean = true, onTap: () -> Unit): Modifier = composed {
    val current = rememberUpdatedState(onTap)
    if (!enabled) {
        this
    } else {
        semantics(mergeDescendants = true) {
            role = Role.Button
            onClick { current.value(); true }
        }.pointerInput(Unit) { detectTapGestures { current.value() } }
    }
}
