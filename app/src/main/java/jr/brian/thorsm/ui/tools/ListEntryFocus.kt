package jr.brian.thorsm.ui.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import jr.brian.thorsm.ui.focus.focusWhenShown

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
            !focus.placed && hasRows -> focus.firstRow.focusWhenShown(logTag) { "the list's first row" }
            !focus.placed -> focus.waiting.focusWhenShown(logTag) { "the list's waiting control" }
            entersList(hasRows, focus.onWaiting) -> focus.firstRow.focusWhenShown(logTag) { "the list's first row" }
        }
        focus.placed = true
    }
}

/** Focus moves into the list when it has rows and is still on the waiting control. */
internal fun entersList(hasRows: Boolean, onWaiting: Boolean): Boolean = hasRows && onWaiting
