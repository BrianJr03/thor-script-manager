package jr.brian.thorsm.ui.focus

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester

/**
 * Where a control sits in the composition: its composite key hash, plus which of the live controls sharing that hash
 * it is (controls repeated in a loop without a `key` share one). A [FocusRequester] dies with its section, since only
 * the shown section is composed; this key comes back the same when the section is composed again.
 */
data class FocusKey(val hash: Int, val ordinal: Int)

/**
 * The content pane's live controls by [FocusKey], so focus can go back to a control after its section was composed
 * again. Controls [register] while composed and [unregister] when they leave; [focused] reports the one that just took
 * focus to [onFocused]. [R] is the control's focus handle ([FocusRequester] in the app).
 */
class FocusKeys<R : Any> {
    private val live = HashMap<Int, MutableList<R>>()

    /** Called with the key of each control that takes focus. */
    var onFocused: ((FocusKey) -> Unit)? = null

    fun register(hash: Int, control: R) {
        live.getOrPut(hash) { mutableListOf() }.add(control)
    }

    fun unregister(hash: Int, control: R) {
        val controls = live[hash] ?: return
        controls.remove(control)
        if (controls.isEmpty()) live.remove(hash)
    }

    fun focused(hash: Int, control: R) {
        keyOf(hash, control)?.let { onFocused?.invoke(it) }
    }

    fun keyOf(hash: Int, control: R): FocusKey? =
        live[hash]?.indexOf(control)?.takeIf { it >= 0 }?.let { FocusKey(hash, it) }

    /** The live control at [key]; null when it is gone (its section isn't shown, or the content changed). */
    fun resolve(key: FocusKey): R? = live[key.hash]?.getOrNull(key.ordinal)
}

/** The content pane's [FocusKeys], provided by the top screen; null elsewhere, where nothing is remembered. */
val LocalFocusKeys = staticCompositionLocalOf<FocusKeys<FocusRequester>?> { null }
