package jr.brian.thorsm.ui.focus

import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.sign

/**
 * How far the right stick's vertical axis scrolls. Pure, so the feel is tested without a device.
 */
object RightStickCurve {
    /** Tilt at or below this is ignored: a resting stick never reads exactly 0. */
    const val DEAD_ZONE = 0.2f

    /** The longest frame step counted, so a stalled frame doesn't jump the text. */
    const val MAX_FRAME_NANOS = 50_000_000L

    private const val NANOS_PER_SECOND = 1_000_000_000f

    /**
     * Signed speed for an [axis] reading (-1 up to 1 down), as a fraction of full speed: 0 inside [deadZone], then the
     * square of the tilt past it, so a light push reads slowly and a full push moves fast.
     */
    fun speedFactor(axis: Float, deadZone: Float = DEAD_ZONE): Float {
        if (axis.isNaN()) return 0f
        val tilt = abs(axis).coerceAtMost(1f)
        if (tilt <= deadZone) return 0f
        val past = (tilt - deadZone) / (1f - deadZone)
        return sign(axis) * past * past
    }

    /** Pixels to scroll for one frame of [frameNanos] at [factor] of [maxPxPerSecond]. Positive scrolls down. */
    fun frameDelta(factor: Float, frameNanos: Long, maxPxPerSecond: Float): Float =
        factor * maxPxPerSecond * frameNanos.coerceIn(0L, MAX_FRAME_NANOS) / NANOS_PER_SECOND
}

/**
 * Right-stick scrolling for long text. Each window feeds the stick in through [feed] (the activity from
 * `dispatchGenericMotionEvent`, a dialog through [RightStickWindowInput], since a dialog is its own window), and the
 * scrollable shown last ([RightStickScrollTarget]) scrolls while the stick is held. Only a target in the window the input
 * came from moves, so a dialog never scrolls the screen behind it. The stick is only read, never consumed: the left
 * stick and the D-pad keep moving focus.
 */
class RightStickScroll {
    /** [window] is looked up when input arrives, so a view attached after registering still matches. */
    private class Registration(val target: Any, val window: () -> Any)

    private val targets = mutableListOf<Registration>()
    private val _active = MutableStateFlow<Any?>(null)
    private val _speed = MutableStateFlow(0f)

    /** The target that scrolls now: the one registered last. */
    val activeTarget: StateFlow<Any?> = _active.asStateFlow()

    /** The stick's [RightStickCurve.speedFactor] for the active target; 0 while it rests. */
    val speed: StateFlow<Float> = _speed.asStateFlow()

    /** Makes [target], shown in [window] (its root view), the one the stick scrolls. */
    fun register(target: Any, window: () -> Any) {
        targets.removeAll { it.target === target }
        targets += Registration(target, window)
        updateActive()
    }

    fun unregister(target: Any) {
        if (targets.removeAll { it.target === target }) updateActive()
    }

    /** A reading of the vertical axis from [window]; ignored unless the active target is in that window. */
    fun onAxis(window: Any, value: Float) {
        _speed.value = if (targets.lastOrNull()?.window?.invoke() === window) RightStickCurve.speedFactor(value) else 0f
    }

    /** Stops scrolling, e.g. when the window loses focus and the stick's release would never arrive. */
    fun release() {
        _speed.value = 0f
    }

    fun isDriving(target: Any): Boolean = _active.value === target && _speed.value != 0f

    /** Suspends until the stick is tilted with [target] active. */
    suspend fun awaitDriving(target: Any) {
        combine(_active, _speed) { active, speed -> active === target && speed != 0f }.first { it }
    }

    /** Reads the right stick's vertical axis from a joystick [event] that reached [window]. Never consumes it. */
    fun feed(event: MotionEvent, window: Any) {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.actionMasked == MotionEvent.ACTION_MOVE) {
            onAxis(window, event.getAxisValue(MotionEvent.AXIS_RZ))
        }
    }

    // A new target starts still: a stick already held for the old one shouldn't run it off.
    private fun updateActive() {
        val top = targets.lastOrNull()?.target
        if (top !== _active.value) {
            _active.value = top
            _speed.value = 0f
        }
    }
}

/** The app's right stick, provided by the activity; null in previews. */
val LocalRightStickScroll = staticCompositionLocalOf<RightStickScroll?> { null }

/**
 * Lets the right stick scroll [state] while this is in the composition. The scroll follows the stick directly, frame by
 * frame, and stops the moment it's released (no easing or fling), so like a touch drag it stays the same with reduced
 * motion. A touch drag takes over from the stick.
 */
@Composable
fun RightStickScrollTarget(state: ScrollableState) {
    val stick = LocalRightStickScroll.current ?: return
    val view = LocalView.current
    val target = remember { Any() }
    val maxPxPerSecond by rememberUpdatedState(with(LocalDensity.current) { ThorSmTheme.motion.stickScrollSpeed.toPx() })
    DisposableEffect(stick, target, view) {
        stick.register(target) { view.rootView }
        onDispose { stick.unregister(target) }
    }
    LaunchedEffect(stick, target, state) {
        while (true) {
            stick.awaitDriving(target)
            try {
                state.scroll { followStick(stick, target) { maxPxPerSecond } }
            } catch (e: CancellationException) {
                // A touch drag interrupted the stick; try again next frame unless this effect itself is ending.
                ensureActive()
                withFrameNanos { }
            }
        }
    }
}

private suspend fun ScrollScope.followStick(stick: RightStickScroll, target: Any, maxPxPerSecond: () -> Float) {
    var last = withFrameNanos { it }
    while (stick.isDriving(target)) {
        val delta = withFrameNanos { now ->
            RightStickCurve.frameDelta(stick.speed.value, now - last, maxPxPerSecond()).also { last = now }
        }
        scrollBy(delta)
    }
}

/**
 * Feeds the right stick from the window this is composed in. A dialog is its own window, so the activity never sees its
 * input; put this in the dialog's content. Lets every event through.
 */
@Composable
fun RightStickWindowInput() {
    val stick = LocalRightStickScroll.current ?: return
    val view = LocalView.current
    DisposableEffect(stick, view) {
        view.setOnGenericMotionListener { v, event ->
            stick.feed(event, v.rootView)
            false
        }
        onDispose {
            view.setOnGenericMotionListener(null)
            stick.release()
        }
    }
}
