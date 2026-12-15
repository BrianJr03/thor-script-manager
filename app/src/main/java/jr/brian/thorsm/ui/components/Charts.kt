package jr.brian.thorsm.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlin.math.sin

/** A point on a time chart: x in seconds (any epoch), y in the series' unit. */
data class ChartPoint(val x: Long, val y: Float)

/** A vertical marker on a time chart, e.g. a drop with its rule and the MB it freed. */
data class ChartMarker(val x: Long, val color: Color, val label: String?)

/**
 * A line chart over time with vertical event markers. [maxLabel] and [minLabel] are the formatted extremes, shown at
 * the left edge; [description] is read by accessibility services. [dotsOnly] draws a dot per point and no line, for
 * points that aren't one series (each snapshot's size). [markerTicks] draws markers as short ticks on the bottom edge
 * instead of dashed lines across the chart, for many markers that would crowd it.
 */
@Composable
fun TimeSeriesChart(
    title: String,
    points: List<ChartPoint>,
    color: Color,
    xRange: LongRange,
    maxLabel: String,
    minLabel: String,
    description: String,
    modifier: Modifier = Modifier,
    markers: List<ChartMarker> = emptyList(),
    maxGapSeconds: Long = DEFAULT_MAX_GAP_SECONDS,
    dotsOnly: Boolean = false,
    markerTicks: Boolean = false,
    legend: @Composable () -> Unit = {},
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val measurer = rememberTextMeasurer()
    val markerStyle = ThorSmTheme.type.caption.copy(color = colors.textSecondary)
    val axisStyle = ThorSmTheme.type.caption.copy(color = colors.textTertiary)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text(title, style = ThorSmTheme.type.subtitle, color = color)
            legend()
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(spacing.chartHeight)
                .semantics { contentDescription = description },
        ) {
            val stroke = spacing.chartStroke.toPx()
            val markerStroke = spacing.markerStroke.toPx()
            val tickHeight = spacing.md.toPx()
            val span = (xRange.last - xRange.first).coerceAtLeast(1)
            val maxY = points.maxOfOrNull { it.y }?.takeIf { it > 0f } ?: 1f
            fun xOf(x: Long) = ((x - xRange.first).toFloat() / span) * size.width
            fun yOf(y: Float) = size.height - (y / maxY) * (size.height - stroke) - stroke / 2

            drawLine(colors.border, Offset(0f, size.height), Offset(size.width, size.height), markerStroke)
            drawLine(colors.border, Offset(0f, 0f), Offset(size.width, 0f), markerStroke, pathEffect = DASH)

            var lastLabelEnd = -1f
            markers.sortedBy { it.x }.forEach { marker ->
                val x = xOf(marker.x)
                if (markerTicks) {
                    drawLine(marker.color, Offset(x, size.height - tickHeight), Offset(x, size.height), stroke)
                } else {
                    drawLine(marker.color, Offset(x, 0f), Offset(x, size.height), markerStroke, pathEffect = DASH)
                }
                if (marker.label != null) {
                    drawMarkerLabel(measurer, marker.label, x, lastLabelEnd, markerStyle)?.let { lastLabelEnd = it + stroke * LABEL_GAP_STROKES }
                }
            }

            if (dotsOnly) {
                points.forEach { p -> drawCircle(color, stroke * 2, Offset(xOf(p.x), yOf(p.y))) }
            } else if (points.size >= 2) {
                val path = Path()
                // No line across a stretch without readings: it would look like a slow trend that never happened.
                points.forEachIndexed { i, p ->
                    if (i == 0 || p.x - points[i - 1].x > maxGapSeconds) path.moveTo(xOf(p.x), yOf(p.y)) else path.lineTo(xOf(p.x), yOf(p.y))
                }
                drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            } else if (points.size == 1) {
                drawCircle(color, stroke * 2, Offset(xOf(points[0].x), yOf(points[0].y)))
            }
            drawText(measurer, maxLabel, Offset(stroke, stroke), axisStyle)
            val minLayout = measurer.measure(minLabel, axisStyle)
            drawText(minLayout, topLeft = Offset(stroke, size.height - minLayout.size.height - stroke))
        }
    }
}

/** Draws [label] right of [x] near the top, unless it would overlap the label ending at [after]; returns its end. */
private fun DrawScope.drawMarkerLabel(
    measurer: TextMeasurer,
    label: String,
    x: Float,
    after: Float,
    style: TextStyle,
): Float? {
    val layout = measurer.measure(label, style)
    val left = (x + MARKER_LABEL_OFFSET).coerceAtMost(size.width - layout.size.width)
    if (left < after) return null
    drawText(layout, topLeft = Offset(left, size.height * MARKER_LABEL_TOP))
    return left + layout.size.width
}

/** A small line of recent values with no axes (live memory, the control panel). */
@Composable
fun Sparkline(values: List<Float>, color: Color, description: String, modifier: Modifier = Modifier) {
    val stroke = ThorSmTheme.spacing.chartStroke
    Canvas(modifier.semantics { contentDescription = description }) {
        if (values.size < 2) return@Canvas
        val max = values.max().takeIf { it > 0f } ?: 1f
        val min = values.min().coerceAtMost(max * SPARK_FLOOR)
        val range = (max - min).takeIf { it > 0f } ?: 1f
        val step = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val y = size.height - ((v - min) / range) * size.height
            if (i == 0) path.moveTo(0f, y) else path.lineTo(i * step, y)
        }
        drawPath(path, color, style = Stroke(stroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The script logs a reading every minute while a watched app is open; a longer gap means it logged nothing. */
private const val DEFAULT_MAX_GAP_SECONDS = 5 * 60L
private val DASH = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
private const val MARKER_LABEL_OFFSET = 4f
private const val MARKER_LABEL_TOP = 0.18f
private const val LABEL_GAP_STROKES = 2f
private const val SPARK_FLOOR = 0.8f

@ThemePreviews
@Composable
private fun ChartsPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            val points = (0L..30L).map { ChartPoint(it * 60, (2_000_000 + 1_500_000 * sin(it / 4.0)).toFloat()) }
            TimeSeriesChart(
                title = "Free memory",
                points = points,
                color = ThorSmTheme.colors.ram,
                xRange = 0L..1800L,
                maxLabel = "3.4 GB",
                minLabel = "0",
                description = "",
                markers = listOf(ChartMarker(600, ThorSmTheme.colors.drop, "cache +4.3 GB"), ChartMarker(1200, ThorSmTheme.colors.plus, "plus 15")),
            )
            Sparkline(points.map { it.y }, ThorSmTheme.colors.ram, "", Modifier.fillMaxWidth().height(ThorSmTheme.spacing.sparklineHeight))
        }
    }
}
