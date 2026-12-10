package jr.brian.thorsm.ui.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import jr.brian.thorsm.core.AppLog

/**
 * Where focus goes in a picker or list that reads its rows after it opens. It starts on [waiting] (Cancel, Close),
 * which can always take focus while Save waits for the list, and moves to [firstRow] once there are rows, but only
 * while it's still on [waiting]: a user who moved on keeps their place. Without rows (empty, an error) it stays on
 * [waiting], the way out.
 */
@Stable
class ListEntryFocus {
    val waiting = FocusRequester()
    val firstRow = FocusRequester()

    /** [waiting] has focus. */
    var onWaiting by mutableStateOf(false)
        private set

    /** Goes on the waiting control, so the list knows whether the user moved off it. */
    val waitingModifier: Modifier = Modifier.onFocusChanged { onWaiting = it.isFocused }

    /** The first focus has been given (or focus went back to a row instead), so only the move into the list is left. */
    internal var placed = false
}

@Composable
fun rememberListEntryFocus(): ListEntryFocus = remember { ListEntryFocus() }

/**
 * Gives [focus] its first focus when the list opens and moves it into the list once [hasRows] turns true. With
 * [active] false (focus is going back to a row instead), it does neither.
 */
@Composable
fun ListEntryFocusEffect(focus: ListEntryFocus, hasRows: Boolean, logTag: String, active: Boolean = true) {
    // One effect, so rows that arrive while the first focus waits for its control restart it toward the first row.
    LaunchedEffect(hasRows) {
        when {
            !active -> Unit
            !focus.placed -> (if (hasRows) focus.firstRow else focus.waiting).focusWhenShown(logTag)
            entersList(hasRows, focus.onWaiting) -> focus.firstRow.focusWhenShown(logTag)
        }
        focus.placed = true
    }
}

/** Focus moves into the list when it has rows and is still on the waiting control. */
internal fun entersList(hasRows: Boolean, onWaiting: Boolean): Boolean = hasRows && onWaiting

/**
 * Moves focus to this control once it's on screen. A lazy list lays out its rows (and its header) after the effects of
 * the frame that added them have run, so a request made right away finds nothing there; this tries again for a few
 * frames before it gives up, logged.
 */
suspend fun FocusRequester.focusWhenShown(logTag: String, frames: Int = SHOW_FRAMES): Boolean {
    repeat(frames) {
        if (tryFocus()) return true
        withFrameNanos { }
    }
    return focusOrLog(logTag)
}

/** Frames [focusWhenShown] waits for its control to be laid out. */
private const val SHOW_FRAMES = 3

/** Moves focus here without logging; false when the control isn't on screen yet or refused it. */
private fun FocusRequester.tryFocus(): Boolean = try {
    requestFocus()
} catch (_: IllegalStateException) {
    false
}

/**
 * Moves focus to this control; false, logged, when it can't take it (not on screen, or disabled). Logged rather than
 * thrown, since a lost focus request leaves the gamepad stuck rather than crashing.
 */
fun FocusRequester.focusOrLog(logTag: String): Boolean {
    val moved = try {
        requestFocus()
    } catch (e: IllegalStateException) {
        AppLog.w(logTag, e) { "focus request for a control that isn't on screen" }
        return false
    }
    if (!moved) AppLog.w(logTag) { "focus request refused" }
    return moved
}
