package jr.brian.thorsm.ui.focus

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import jr.brian.thorsm.core.AppLog

/**
 * [FocusRequester.requestFocus], logged instead of hidden. A request for a control that has left the screen can throw,
 * and one for a control that isn't attached yet (or refuses focus) just returns false, so both are logged as a warning
 * under [tag], naming the control with [what]. A lost focus request leaves the gamepad stuck, so it's worth a log line,
 * but never a crash. True when focus moved.
 *
 * [direction] is passed on to `requestFocus(direction)`; null keeps the plain `requestFocus()`. A caller that retries
 * until focus lands, and logs its own final failure, passes [logRefused] false so the expected early refusals stay
 * quiet (a throw is still logged).
 */
fun FocusRequester.requestFocusOrLog(
    tag: String,
    direction: FocusDirection? = null,
    logRefused: Boolean = true,
    what: () -> String,
): Boolean = focusOrLog(tag, logRefused, what) { if (direction == null) requestFocus() else requestFocus(direction) }

/**
 * Moves focus to this control once it's on screen. A lazy list lays out its rows (and its header) after the effects of
 * the frame that added them have run, so a request made right away finds nothing there; this tries again, quietly, for
 * a few [frames] before a last [requestFocusOrLog] that logs the failure under [tag], naming the control with [what].
 */
suspend fun FocusRequester.focusWhenShown(tag: String, frames: Int = SHOW_FRAMES, what: () -> String): Boolean {
    repeat(frames) {
        if (tryFocus()) return true
        withFrameNanos { }
    }
    return requestFocusOrLog(tag, what = what)
}

/** Frames [focusWhenShown] waits for its control to be laid out. */
private const val SHOW_FRAMES = 3

/** Moves focus here without logging; false when the control isn't on screen yet or refused it. */
private fun FocusRequester.tryFocus(): Boolean = try {
    requestFocus()
} catch (_: IllegalStateException) {
    false
}

/** Runs [request]; logs under [tag] when it throws [IllegalStateException], or when it returns false and [logRefused]. */
internal inline fun focusOrLog(
    tag: String,
    logRefused: Boolean,
    noinline what: () -> String,
    request: () -> Boolean,
): Boolean {
    val moved = try {
        request()
    } catch (e: IllegalStateException) {
        AppLog.w(tag, e) { "cannot focus ${what()}: it has left the screen" }
        return false
    }
    if (!moved && logRefused) AppLog.w(tag) { "cannot focus ${what()}: not on screen yet, or it refused focus" }
    return moved
}
