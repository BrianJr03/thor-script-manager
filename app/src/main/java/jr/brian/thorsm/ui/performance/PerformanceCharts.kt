package jr.brian.thorsm.ui.performance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.log.LogEvent
import jr.brian.thorsm.data.log.ScriptSession
import jr.brian.thorsm.ui.components.ChartMarker
import jr.brian.thorsm.ui.components.ChartPoint
import jr.brian.thorsm.ui.formatMbFromKb
import jr.brian.thorsm.ui.theme.ThorSmTheme
import java.time.LocalDateTime
import java.time.ZoneOffset

/** A session's samples as chart series, x in seconds. */
data class ChartData(
    val range: LongRange,
    val free: List<ChartPoint>,
    val cache: List<ChartPoint>,
    val psi: List<ChartPoint>,
    val normalFree: List<ChartPoint>,
)

fun LocalDateTime.chartX(): Long = toEpochSecond(ZoneOffset.UTC)

fun chartData(session: ScriptSession): ChartData {
    val samples = session.samples
    return ChartData(
        range = session.firstTime.chartX()..session.lastTime.chartX(),
        free = samples.map { ChartPoint(it.time.chartX(), it.freeKb.toFloat()) },
        cache = samples.map { ChartPoint(it.time.chartX(), it.fileCacheKb.toFloat()) },
        psi = samples.mapNotNull { s -> s.psiFull10?.let { ChartPoint(s.time.chartX(), it.toFloat()) } },
        normalFree = samples.mapNotNull { s -> s.normalFreeKb?.let { ChartPoint(s.time.chartX(), it.toFloat()) } },
    )
}

@Composable
fun rememberChartData(session: ScriptSession): ChartData = remember(session) { chartData(session) }

/** Drops (rule + MB freed), plus passes (blocks switched on or moved) and restores, as chart markers. */
@Composable
fun chartMarkers(events: List<LogEvent>): List<ChartMarker> {
    val colors = ThorSmTheme.colors
    return events.mapNotNull { event ->
        when (event) {
            is LogEvent.Drop -> ChartMarker(
                event.time.chartX(),
                colors.drop,
                stringResource(R.string.marker_drop, event.rule, formatMbFromKb(event.freedKb.coerceAtLeast(0))),
            )
            is LogEvent.AppStarted -> event.plus?.takeIf { it.onlined + it.moved > 0 }?.let {
                ChartMarker(event.time.chartX(), colors.plus, stringResource(R.string.marker_plus, it.onlined + it.moved))
            }
            is LogEvent.PlusRun -> event.plus.takeIf { it.onlined + it.moved > 0 }?.let {
                ChartMarker(event.time.chartX(), colors.plus, stringResource(R.string.marker_plus, it.onlined + it.moved))
            }
            is LogEvent.AppClosed -> event.restored.takeIf { it > 0 }?.let {
                ChartMarker(event.time.chartX(), colors.cache, stringResource(R.string.marker_restore, it))
            }
            is LogEvent.RestoreRetry -> event.restored.takeIf { it > 0 }?.let {
                ChartMarker(event.time.chartX(), colors.cache, stringResource(R.string.marker_restore, it))
            }
            else -> null
        }
    }
}
