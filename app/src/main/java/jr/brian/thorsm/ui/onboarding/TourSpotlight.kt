package jr.brian.thorsm.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The tour's dimming layer, with a cutout over [hole] (layer coordinates) in the card shape and an accent ring with a
 * pulsing halo. The cutout closes to a point when there's nothing to show, and glides and resizes between targets.
 * With reduced motion it jumps and the halo doesn't pulse.
 */
@Composable
internal fun TourSpotlight(hole: Rect?, layerSize: IntSize, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val shape = ThorSmTheme.shapes.card
    val w = layerSize.width.toFloat()
    val h = layerSize.height.toFloat()
    val target = hole ?: Rect(Offset(w / 2, h / 2), Offset(w / 2, h / 2))
    val holeAnim = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val started = remember { BooleanArray(1) }
    LaunchedEffect(target, layerSize) {
        if (layerSize == IntSize.Zero) return@LaunchedEffect
        if (!started[0]) {
            started[0] = true
            holeAnim.snapTo(Rect(target.center, target.center))
        }
        holeAnim.animateTo(target, motion.spotlight())
    }
    val pulse = tourPulse()
    val density = LocalDensity.current
    val ring = with(density) { spacing.focusRing.toPx() }
    val halo = with(density) { spacing.spotlightHalo.toPx() }
    val haloReach = with(density) { spacing.spotlightHaloReach.toPx() }
    val pulseAlpha = motion.tourPulseAlpha
    Canvas(modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawRect(colors.scrim)
        val r = holeAnim.value
        if (r.width < 1f || r.height < 1f) return@Canvas
        // Clear ignores the color: it punches the cutout through the scrim.
        drawShape(shape, r, colors.scrim, Fill, BlendMode.Clear)
        val t = pulse.value
        val grow = ring + t * haloReach
        drawShape(shape, r.inflate(grow), colors.accent.copy(alpha = pulseAlpha * (1f - t)), Stroke(halo))
        drawShape(shape, r, colors.accent, Stroke(ring))
    }
}

/** 0 to 1 and back, forever; stays at 0 when the motion tokens turn the pulse off. */
@Composable
private fun tourPulse(): State<Float> {
    val motion = ThorSmTheme.motion
    if (!motion.tourPulse) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "tourPulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(motion.tourPulseMs, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "tourPulse",
    )
}

/** Draws [shape] filling [rect], in [color] with [style]. */
private fun DrawScope.drawShape(shape: Shape, rect: Rect, color: Color, style: DrawStyle, blendMode: BlendMode = BlendMode.SrcOver) {
    val outline = shape.createOutline(Size(rect.width, rect.height), layoutDirection, this)
    translate(rect.left, rect.top) { drawOutline(outline, color, style = style, blendMode = blendMode) }
}
