package jr.brian.thorsm.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import jr.brian.thorsm.ui.focus.RightStickScrollTarget
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Long text in a bounded area (give it a height through [modifier]) that scrolls by touch and with the right stick,
 * with a scrollbar on the right when it doesn't fit. The D-pad doesn't stop on it.
 */
@Composable
fun ScrollingText(
    text: String,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    style: TextStyle = ThorSmTheme.type.body,
    color: Color = ThorSmTheme.colors.textSecondary,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    RightStickScrollTarget(scroll)
    Text(
        text,
        modifier
            .verticalScrollbar(scroll, thumb = colors.textTertiary, track = colors.surfaceHigh, width = spacing.scrollbar, minLength = spacing.xxl)
            .verticalScroll(scroll)
            .padding(end = spacing.lg),
        style = style,
        color = color,
    )
}

/** Where a scrollbar's thumb sits: its [top] and [length] in pixels along the viewport. */
data class ScrollbarThumb(val top: Float, val length: Float)

/**
 * The thumb for a [viewport] that scrolls [maxScroll] pixels and is at [scroll]: as long as the share of the content
 * on screen (at least [minLength]), and as far down as the scroll. Null when nothing scrolls.
 */
fun scrollbarThumb(viewport: Float, maxScroll: Int, scroll: Int, minLength: Float): ScrollbarThumb? {
    // Int.MAX_VALUE is a ScrollState that hasn't been measured yet.
    if (viewport <= 0f || maxScroll <= 0 || maxScroll == Int.MAX_VALUE) return null
    val length = (viewport * viewport / (viewport + maxScroll)).coerceIn(minLength.coerceAtMost(viewport), viewport)
    val top = (viewport - length) * scroll.coerceIn(0, maxScroll) / maxScroll
    return ScrollbarThumb(top, length)
}

/** Draws a scrollbar for [scroll] at the right edge. Put it before `verticalScroll` so it stays put while the text moves. */
fun Modifier.verticalScrollbar(scroll: ScrollState, thumb: Color, track: Color, width: Dp, minLength: Dp): Modifier =
    drawWithContent {
        drawContent()
        val bar = scrollbarThumb(size.height, scroll.maxValue, scroll.value, minLength.toPx()) ?: return@drawWithContent
        val widthPx = width.toPx()
        val left = size.width - widthPx
        val radius = CornerRadius(widthPx / 2)
        drawRoundRect(track, Offset(left, 0f), Size(widthPx, size.height), radius)
        drawRoundRect(thumb, Offset(left, bar.top), Size(widthPx, bar.length), radius)
    }

@ThemePreviews
@Composable
private fun ScrollingTextPreview() {
    PreviewSurface {
        ScrollingText(PREVIEW_LONG_TEXT, Modifier.height(ThorSmTheme.spacing.chartHeight))
    }
}

private val PREVIEW_LONG_TEXT = List(6) {
    "After a game, more RAM now goes back to power saving. The GPU keeps some freed memory for itself, and on one Thor " +
        "Max this held back most of the RAM."
}.joinToString("\n\n")
