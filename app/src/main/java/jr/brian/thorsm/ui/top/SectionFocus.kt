package jr.brian.thorsm.ui.top

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import jr.brian.thorsm.ui.focus.FocusKey
import jr.brian.thorsm.ui.focus.FocusKeys
import jr.brian.thorsm.ui.focus.FocusedBounds
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.focus.verticalFocusTrap

/**
 * Where focus goes in the top screen's content pane: back to the control last used in the shown section, else the
 * section's first control. Provide [keys] as `LocalFocusKeys` and attach [pane] to the content pane's focus group;
 * call [show] whenever the shown section changes, and [forget] when the sections' controls are another script's.
 *
 * Before the shown controls leave (a section change, a script switch), [hold] parks focus on the pane itself. Without
 * it the focused control leaves with nothing in its place, Android hands focus to the first control on screen (the
 * script switcher at the top of the rail), and the switcher flashes its focus ring for a frame. The pane can take focus
 * only while [holding] (its focus properties read it), and lets go when [enter] moves focus into the new controls, or
 * on [release] once focus moved on another way.
 */
class SectionFocus(private val tracker: FocusedBounds) {
    private val memory = SectionFocusMemory<TopSection, FocusKey>()
    val keys = FocusKeys<FocusRequester>().apply { onFocused = memory::focused }
    val pane = FocusRequester()

    /** True while the pane may hold focus itself, from [hold] to the next [enter] or [release]. */
    var holding by mutableStateOf(false)
        private set

    fun show(section: TopSection) {
        // The tracker's control belongs to the section being left; [memory] keeps it for coming back.
        if (memory.shown != section) tracker.lastInPane = null
        memory.show(section)
    }

    fun forget() {
        tracker.lastInPane = null
        memory.forget()
    }

    /** Parks focus on the pane itself until [enter]. False, and not holding, when the pane couldn't take it. */
    fun hold(): Boolean {
        holding = true
        // Set again after the request: on the way the pane is told it lost focus (its control's ancestors are), which
        // [release]s it.
        holding = pane.requestFocusOrLog(TAG) { "the content pane, to hold focus" }
        return holding
    }

    /** The pane stops holding focus itself: focus moved on to one of its controls or out of it. */
    fun release() {
        holding = false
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
        // A holding pane would take this request itself: let go first, and hold on again when no control took focus.
        val held = holding
        holding = false
        return pane.enter { "the content pane" }.also { entered -> if (!entered) holding = held }
    }

    private fun FocusRequester.enter(what: () -> String): Boolean =
        requestFocusOrLog(TAG, FocusDirection.Enter, logRefused = false, what = what)
}

private const val TAG = "SectionFocus"

/**
 * The content pane's focus group for [focus]: [SectionFocus.pane] finds it, it takes focus itself only while
 * [SectionFocus.holding], and Up/Down/Left can't leave it ([verticalFocusTrap]).
 */
fun Modifier.sectionFocusPane(focus: SectionFocus): Modifier = this
    .onFocusChanged { if (!it.isFocused) focus.release() }
    .focusRequester(focus.pane)
    .focusProperties { canFocus = focus.holding }
    .verticalFocusTrap(trapLeft = true)
