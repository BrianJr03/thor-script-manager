package jr.brian.thorsm.ui.onboarding

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.max
import kotlin.math.min

/** Spacing for [placeCallout], in pixels: the gap to the cutout, the margin to the edges, the shortest cutout. */
data class TourMetrics(val gap: Float, val margin: Float, val minHole: Float)

/**
 * Where the spotlight's cutout and the callout go on a layer of [layer] size. [hole] is null for a step without a
 * spot (or whose target isn't on screen): no cutout, callout centered.
 */
data class TourPlacement(val hole: Rect?, val callout: Offset)

/**
 * Places the callout for a cutout at [hole] (layer coordinates, already padded): beside a spot outside the pane
 * ([inPane] false: right of the rail, left of the side panel), below a pane spot (or above it when there's no room
 * below), centered with no spot. On the short top screen a tall
 * target (a long list) leaves no room either way, so its cutout is cut short to fit the callout underneath, or, for a
 * target too low for that, cut at the top to fit the callout above.
 */
fun placeCallout(hole: Rect?, inPane: Boolean, layer: Size, callout: Size, metrics: TourMetrics): TourPlacement {
    val w = layer.width
    val h = layer.height
    val cw = callout.width
    val ch = callout.height
    val (gap, margin, minHole) = metrics
    if (hole == null || layer.isEmptyArea()) {
        return TourPlacement(null, Offset((w - cw) / 2, (h - ch) / 2))
    }
    if (!inPane) {
        // Beside it: right of a spot on the left (the rail), left of one on the right edge (the side control panel).
        val roomRight = hole.right + gap + cw <= w - margin
        val roomLeft = hole.left - gap - cw >= margin
        val x = if (!roomRight && roomLeft) hole.left - gap - cw else (hole.right + gap).coerceAtMost(w - cw - margin)
        val y = (hole.center.y - ch / 2).coerceIn(margin, max(margin, h - ch - margin))
        return TourPlacement(hole, Offset(x, y))
    }
    val x = (hole.center.x - cw / 2).coerceIn(margin, max(margin, w - cw - margin))
    return when {
        hole.bottom + gap + ch <= h - margin -> TourPlacement(hole, Offset(x, hole.bottom + gap))
        hole.top - gap - ch >= margin -> TourPlacement(hole, Offset(x, hole.top - gap - ch))
        // Cut the cutout short at the bottom, callout under it, while that keeps the callout on screen.
        hole.top + minHole + gap + ch <= h - margin -> {
            val capped = hole.copy(bottom = h - margin - ch - gap)
            TourPlacement(capped, Offset(x, capped.bottom + gap))
        }
        // A target low on the screen (the last card of a section): cut it at the top instead, callout above it.
        else -> {
            val capped = hole.copy(top = min(margin + ch + gap, hole.bottom - minHole))
            val y = (capped.top - gap - ch).coerceIn(margin, max(margin, h - ch - margin))
            TourPlacement(capped, Offset(x, y))
        }
    }
}

private fun Size.isEmptyArea(): Boolean = width <= 0f || height <= 0f
