package jr.brian.thorsm.ui.focus

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

// Gamepad focus plumbing, ported from Command Panel's ui/settings/CompanionWidgets.kt.

@Composable
fun focusState(): MutableState<Boolean> = remember { mutableStateOf(false) }

/** Makes a node focusable, reports focus into [focused], and fires [onActivate] on A / center / enter. */
fun Modifier.focusControl(focused: MutableState<Boolean>, onActivate: () -> Unit): Modifier = composed {
    // Reports this control's on-screen bounds to [LocalFocusedBounds] when it gains focus (pane D-pad handling).
    val tracker = LocalFocusedBounds.current
    val inPane = LocalInContentPane.current
    val bounds = remember { arrayOfNulls<Rect>(1) }
    val requester = remember { FocusRequester() }
    // The pane's controls by their place in the composition, so a section composed again can focus the same one.
    // Not in dialogs: they clear [LocalFocusedBounds], so their buttons never become a section's remembered control.
    val keys = LocalFocusKeys.current.takeIf { inPane && tracker != null }
    val hash = currentCompositeKeyHash
    DisposableEffect(keys, hash, requester) {
        keys?.register(hash, requester)
        onDispose { keys?.unregister(hash, requester) }
    }
    onGloballyPositioned { bounds[0] = it.boundsInRoot() }
        .focusRequester(requester)
        .onFocusChanged {
            focused.value = it.isFocused
            if (it.isFocused) {
                tracker?.rect = bounds[0]
                // Remembered so D-pad Right from the rail can return here.
                if (inPane) tracker?.lastInPane = requester
                keys?.focused(hash, requester)
            }
        }
        .onKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key in ACTIVATE_KEYS) {
                onActivate()
                true
            } else {
                false
            }
        }
        .focusable()
}

private val ACTIVATE_KEYS = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA)

/**
 * The contextual buttons on a focused item: X, Y and Select. Consumes the key only when a handler is set, so the
 * system's fallback (B → Back) still works for keys the item doesn't use.
 */
fun Modifier.gamepadActions(
    onX: (() -> Unit)? = null,
    onY: (() -> Unit)? = null,
    onSelect: (() -> Unit)? = null,
): Modifier = onKeyEvent { e ->
    val handler = when (e.key) {
        Key.ButtonX -> onX
        Key.ButtonY -> onY
        Key.ButtonSelect -> onSelect
        else -> null
    } ?: return@onKeyEvent false
    if (e.type == KeyEventType.KeyDown) handler()
    true
}

/** Bounds of the most recently focused control, so a pane can tell where a D-pad move landed. */
class FocusedBounds {
    var rect: Rect? = null

    /** The control that last had focus inside the content pane (cleared when the section changes). */
    var lastInPane: FocusRequester? = null

    /** Moves focus back to [lastInPane]; false when there's none or it has left the composition. */
    fun returnToPane(): Boolean {
        val r = lastInPane ?: return false
        return r.requestFocusOrLog(TAG) { "the last control in the pane" }
    }
}

/** True for content inside the content pane, so its controls (not the rail's) are remembered for D-pad Right. */
val LocalInContentPane = staticCompositionLocalOf { false }

val LocalFocusedBounds = staticCompositionLocalOf<FocusedBounds?> { null }

/**
 * [BringIntoViewSpec] that reserves [insetPx] at both edges of the viewport, so D-pad focus scrolling doesn't leave
 * the focused card's border flush against the top/bottom of the screen.
 */
@OptIn(ExperimentalFoundationApi::class)
class PaddedBringIntoViewSpec(private val insetPx: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val leadingEdge = offset - insetPx
        val trailingEdge = offset + size - (containerSize - insetPx)
        return when {
            leadingEdge >= 0 && trailingEdge <= 0 -> 0f
            // Taller than the padded window: leave it where it is rather than jitter between edges.
            leadingEdge < 0 && trailingEdge > 0 -> 0f
            abs(leadingEdge) < abs(trailingEdge) -> leadingEdge
            else -> trailingEdge
        }
    }
}

/** Provides a [PaddedBringIntoViewSpec] to every scrollable inside [content]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PaddedBringIntoView(margin: Dp = ThorSmTheme.spacing.focusScrollMargin, content: @Composable () -> Unit) {
    val marginPx = with(LocalDensity.current) { margin.toPx() }
    val spec = remember(marginPx) { PaddedBringIntoViewSpec(marginPx) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/** Scrolls this whole element into view whenever focus lands anywhere inside it (multi-control cards). */
@Composable
fun Modifier.bringIntoViewOnFocus(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    return this
        .bringIntoViewRequester(requester)
        .onFocusChanged { if (it.hasFocus) scope.launch { requester.bringIntoView() } }
}

/**
 * D-pad handling for a scrolling content pane, run after the focused control had its chance:
 * - Up / Down move focus as usual; when there's nothing further that way, the pane scrolls to its very top / bottom.
 * - Left moves to a control on the same row; otherwise it goes to [onLeaveLeft] (the rail).
 */
@Composable
fun Modifier.paneDpadNavigation(scroll: ScrollState, onLeaveLeft: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val tracker = LocalFocusedBounds.current
    return onKeyEvent { e ->
        val direction = when (e.key) {
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            Key.DirectionLeft -> FocusDirection.Left
            else -> return@onKeyEvent false
        }
        if (e.type == KeyEventType.KeyDown) {
            if (direction == FocusDirection.Left) {
                val before = tracker?.rect
                val leaving = tracker?.lastInPane
                val scrollBefore = scroll.value
                val moved = focusManager.moveFocus(direction)
                val after = tracker?.rect
                val sameRow = moved && before != null && after != null && after != before &&
                    after.top < before.bottom && after.bottom > before.top
                if (!sameRow) {
                    // Undo the probe move, so Right from the rail returns to the control actually left.
                    tracker?.lastInPane = leaving
                    scope.launch { scroll.scrollTo(scrollBefore) }
                    onLeaveLeft()
                }
            } else if (!focusManager.moveFocus(direction)) {
                scope.launch { scroll.animateScrollTo(if (direction == FocusDirection.Up) 0 else scroll.maxValue) }
            }
        }
        // Handled here (moved, scrolled or sent to the rail), so default navigation doesn't move focus a second time.
        true
    }
}

/**
 * Keeps D-pad Up/Down inside this group (the rail, or a content pane), so moving past the last control doesn't jump
 * sideways into the other column. With [trapLeft], Left can't leave either: the content pane hands focus to the rail
 * itself (to the current section's item), since the rail item that happens to sit level with a control would open
 * another section. Focus requests still leave normally.
 */
fun Modifier.verticalFocusTrap(trapLeft: Boolean = false): Modifier = focusProperties {
    onExit = {
        val direction = requestedFocusDirection
        if (direction == FocusDirection.Up || direction == FocusDirection.Down || (trapLeft && direction == FocusDirection.Left)) {
            cancelFocusChange()
        }
    }
}.focusGroup()

/**
 * Keeps D-pad Right inside this row of controls, so Right from its last control stops there instead of jumping to a
 * wider row above or below it in the same card. Left is left alone (the pane sends it to the rail).
 */
fun Modifier.rightFocusTrap(): Modifier = focusProperties {
    onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() }
}.focusGroup()

private const val TAG = "GamepadFocus"
