package jr.brian.thorsm.ui.onboarding

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import kotlin.math.max
import kotlin.math.min

/**
 * Where each [TourSpot] is on screen, in root coordinates. Every node tagged with [tourTarget] reports its unclipped
 * bounds; nodes sharing a spot (a header and its cards) are joined into one rect. [paneBounds] is the content pane's
 * visible area ([tourPane]), which in-pane spots are clipped to.
 */
@Stable
class TourTargets {
    private val nodes = mutableStateMapOf<Any, Pair<TourSpot, Rect>>()

    var paneBounds: Rect? by mutableStateOf(null)
        internal set

    /** The spot the shown step lights, or null (no spot, or the tour is hidden). Set by the tour host. */
    var lit: TourSpot? by mutableStateOf(null)
        internal set

    /** The joined bounds of every node marked [spot], or null when none is on screen. */
    fun rectOf(spot: TourSpot): Rect? {
        var out: Rect? = null
        for ((s, r) in nodes.values) {
            if (s != spot) continue
            out = out?.let { Rect(min(it.left, r.left), min(it.top, r.top), max(it.right, r.right), max(it.bottom, r.bottom)) } ?: r
        }
        return out
    }

    /** Where [spot] shows: its bounds, clipped to the pane for in-pane spots; null when it's off screen. */
    fun visibleRectOf(spot: TourSpot): Rect? {
        val rect = rectOf(spot) ?: return null
        if (!spot.inPane) return rect
        val pane = paneBounds ?: return rect
        return if (rect.overlaps(pane)) rect.intersect(pane) else null
    }

    fun put(token: Any, spot: TourSpot, rect: Rect) {
        if (nodes[token] != spot to rect) nodes[token] = spot to rect
    }

    fun remove(token: Any) {
        nodes.remove(token)
    }
}

/** Provided only while the tour runs, so [tourTarget] and [tourPane] cost nothing otherwise. */
val LocalTourTargets = staticCompositionLocalOf<TourTargets?> { null }

/**
 * Marks this element as (part of) [spot] for the tour's spotlight. With [scrollTo] the element scrolls into view when
 * its step shows, so a target further down a section (Settings' Replay card) is lit rather than skipped. Use it on one
 * node per spot: the first one, when the spot joins a header and its cards.
 */
@Composable
fun Modifier.tourTarget(spot: TourSpot, scrollTo: Boolean = false): Modifier {
    val targets = LocalTourTargets.current ?: return this
    val token = remember { Any() }
    DisposableEffect(targets, spot) { onDispose { targets.remove(token) } }
    // Unclipped bounds: a card scrolled partly out of the pane still reports where it really is.
    val marked = onGloballyPositioned { targets.put(token, spot, Rect(it.positionInRoot(), it.size.toSize())) }
    if (!scrollTo) return marked
    val requester = remember { BringIntoViewRequester() }
    val shown = targets.lit == spot
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        // A frame first: the step's section may have only just been composed.
        withFrameNanos { }
        requester.bringIntoView()
    }
    return marked.bringIntoViewRequester(requester)
}

/** Marks this element as the scrolling content pane, the area in-pane spots ([TourSpot.inPane]) are clipped to. */
@Composable
fun Modifier.tourPane(): Modifier {
    val targets = LocalTourTargets.current ?: return this
    DisposableEffect(targets) { onDispose { targets.paneBounds = null } }
    return onGloballyPositioned { targets.paneBounds = it.boundsInRoot() }
}
