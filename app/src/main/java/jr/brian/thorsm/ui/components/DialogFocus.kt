package jr.brian.thorsm.ui.components

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalView
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.ui.focus.LocalFocusedBounds

/**
 * Whether a dialog's first focus goes to its dismiss button instead of confirm: when asked ([focusDismiss]), or when
 * confirm is destructive and dismiss isn't, so a stray A doesn't delete or uninstall.
 */
internal fun dismissTakesFocus(confirm: ButtonKind, dismiss: ButtonKind?, focusDismiss: Boolean): Boolean =
    dismiss != null && (focusDismiss || (confirm == ButtonKind.Danger && dismiss != ButtonKind.Danger))

/**
 * Asks for focus until [isFocused] says it landed, waiting a frame between tries: a dialog's window can still be
 * attaching when its content first composes, and an early request can be lost. True once focused.
 */
internal suspend fun requestUntilFocused(
    isFocused: () -> Boolean,
    request: () -> Unit,
    awaitFrame: suspend () -> Unit,
    attempts: Int = FOCUS_ATTEMPTS,
): Boolean {
    repeat(attempts) {
        if (isFocused()) return true
        request()
        awaitFrame()
    }
    return isFocused()
}

/** [FocusRequester.requestFocus], logged instead of thrown when the control has left the screen. */
internal fun FocusRequester.requestFocusOrLog(what: String): Boolean = try {
    requestFocus()
} catch (e: IllegalStateException) {
    AppLog.w(TAG, e) { "cannot focus $what" }
    false
}

/**
 * Gives focus back to the control that opened a dialog once the dialog leaves: the content pane's last focused
 * control, if it still had focus when the dialog appeared (not when focus was on the rail, or the dialog came up by
 * itself elsewhere). Runs on the host window after the dialog's frame, so a control removed by the same change is
 * simply skipped.
 */
@Composable
internal fun ReturnFocusOnClose() {
    val tracker = LocalFocusedBounds.current
    val hostView = LocalView.current
    DisposableEffect(Unit) {
        val opener = tracker?.lastInPane?.takeIf { it.hasFocusNow() }
        onDispose { opener?.let { hostView.returnFocusTo(it) } }
    }
}

private fun View.returnFocusTo(opener: FocusRequester) {
    post {
        if (!opener.requestFocusOrLog("the dialog's opener")) {
            AppLog.d(TAG) { "the dialog's opener can't take focus back" }
        }
    }
}

/** True when the control behind this requester has focus right now (capture only succeeds on the focused control). */
private fun FocusRequester.hasFocusNow(): Boolean = try {
    captureFocus().also { captured -> if (captured) freeFocus() }
} catch (e: IllegalStateException) {
    AppLog.d(TAG) { "the last focused control has left the screen: ${e.message}" }
    false
}

private const val FOCUS_ATTEMPTS = 5
private const val TAG = "DialogFocus"
