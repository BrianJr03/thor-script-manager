package jr.brian.thorsm.ui.top

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import jr.brian.thorsm.ui.focus.FocusKey
import jr.brian.thorsm.ui.focus.FocusKeys
import jr.brian.thorsm.ui.focus.FocusedBounds
import jr.brian.thorsm.ui.focus.requestFocusOrLog

/**
 * Where focus goes in the top screen's content pane: back to the control last used in the shown section, else the
 * section's first control. Provide [keys] as `LocalFocusKeys` and attach [pane] to the content pane's focus group;
 * call [show] whenever the shown section changes, and [forget] when the sections' controls are another script's.
 */
class SectionFocus(private val tracker: FocusedBounds) {
    private val memory = SectionFocusMemory<TopSection, FocusKey>()
    val keys = FocusKeys<FocusRequester>().apply { onFocused = memory::focused }
    val pane = FocusRequester()

    fun show(section: TopSection) {
        // The tracker's control belongs to the section being left; [memory] keeps it for coming back.
        if (memory.shown != section) tracker.lastInPane = null
        memory.show(section)
    }

    fun forget() {
        tracker.lastInPane = null
        memory.forget()
    }

    /**
     * Focuses the shown section's last used control, else its first one. False when the pane has nothing to focus.
     * Each step falling through to the next (and the caller's own fallback after the last) is expected, so only a
     * request that throws is logged.
     */
    fun enter(): Boolean {
        val remembered = memory.shown?.let(memory::recall)?.let(keys::resolve)
        if (remembered?.enter { "the section's last used control" } == true) return true
        if (tracker.lastInPane?.enter { "the pane's last focused control" } == true) return true
        return pane.enter { "the content pane" }
    }

    private fun FocusRequester.enter(what: () -> String): Boolean =
        requestFocusOrLog(TAG, FocusDirection.Enter, logRefused = false, what = what)
}

private const val TAG = "SectionFocus"
