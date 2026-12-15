package jr.brian.thorsm.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.apps.PackageNames
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val KB_PER_MB = 1024.0
private const val KB_PER_GB = 1024.0 * 1024.0

/** kB as "3.2 GB" or "512 MB". */
@Composable
fun formatKb(kb: Long): String =
    if (kb >= KB_PER_GB) stringResource(R.string.unit_gb, kb / KB_PER_GB) else stringResource(R.string.unit_mb, (kb / KB_PER_MB).toInt())

@Composable
fun formatMbFromKb(kb: Long): String = stringResource(R.string.unit_mb, (kb / KB_PER_MB).toInt())

@Composable
fun formatDuration(duration: Duration): String {
    val hours = duration.toHours()
    val minutes = duration.toMinutesPart()
    return when {
        hours > 0 -> stringResource(R.string.duration_hours_minutes, hours, minutes)
        minutes > 0 -> stringResource(R.string.duration_minutes, minutes)
        else -> stringResource(R.string.duration_seconds, duration.toSecondsPart())
    }
}

private val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
private val TIME: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val DATE: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

fun formatDateTime(time: LocalDateTime): String = DATE_TIME.format(time)

fun formatTime(time: LocalDateTime): String = TIME.format(time)

fun formatDate(instant: Instant): String = DATE.format(instant.atZone(ZoneId.systemDefault()))

fun formatDay(day: LocalDate): String = DATE.format(day)

/** [text] a script wrote (its status line), with the app names in [appNames] in place of package names. */
@Composable
fun withAppNames(text: String, appNames: Map<String, String>): String =
    PackageNames.withAppNames(text, appNames, stringResource(R.string.app_names_separator))

const val BYTES_PER_KB = 1024L
