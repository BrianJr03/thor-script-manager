package jr.brian.thorsm.ui.onboarding

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.max

/** Spacing for [placeCallout], in pixels: the gap to the cutout, the margin to the edges, the shortest cutout. */
data class TourMetrics(val gap: Float, val margin: Float, val minHole: Float)

/**
 * Where the spotlight's cutout and the callout go on a layer of [layer] size. [hole] is null for a step without a
 * spot (or whose target isn't on screen): no cutout, callout centered.
 */
data class TourPlacement(val hole: Rect?, val callout: Offset)

/**
 * Places the callout for a cutout at [hole] (layer coordinates, already padded): beside a rail spot ([inPane] false),
 * below a pane spot (or above it when there's no room below), centered with no spot. On the short top screen a tall
 * target (a long list) leaves no room either way, so its cutout is cut short to fit the callout underneath.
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
        val x = (hole.right + gap).coerceAtMost(w - cw - margin)
        val y = (hole.center.y - ch / 2).coerceIn(margin, max(margin, h - ch - margin))
        return TourPlacement(hole, Offset(x, y))
    }
    val x = (hole.center.x - cw / 2).coerceIn(margin, max(margin, w - cw - margin))
    return when {
        hole.bottom + gap + ch <= h - margin -> TourPlacement(hole, Offset(x, hole.bottom + gap))
        hole.top - gap - ch >= margin -> TourPlacement(hole, Offset(x, hole.top - gap - ch))
        else -> {
            val capped = hole.copy(bottom = max(h - margin - ch - gap, hole.top + minHole))
            TourPlacement(capped, Offset(x, capped.bottom + gap))
        }
    }
}

private fun Size.isEmptyArea(): Boolean = width <= 0f || height <= 0f
