package jr.brian.thorsm.data.log

import java.time.LocalDateTime

/** A log line's time and the text after it. */
data class StampedLine(val time: LocalDateTime, val body: String)

/**
 * Reads the `MM-dd HH:mm:ss <text>` lines both scripts write (AynRamScript's dropcache_log.txt, SaveScript's
 * savescript_log.txt). Lines without that stamp are left out. Pure Kotlin, no Android types.
 *
 * The stamp has no year. Years are assigned backward from [now]: the last line is in [now]'s year (or the year before,
 * if that would put it in the future), and each step back across a new year (December before January) moves one year
 * back.
 *
 * A handheld that boots before its clock syncs logs a few lines with a wrong date (seen on a Thor: `10-03` lines among
 * December ones). Such a line, which goes back in time, takes the time of the next line with a good clock (the same
 * boot once the clock synced), so the lines stay in order.
 */
class LogClock(private val now: LocalDateTime = LocalDateTime.now()) {

    fun stamp(text: String): List<StampedLine> {
        val raw = text.lineSequence()
            .map { it.trimEnd('\r') }
            .mapNotNull { line -> LINE.matchEntire(line)?.let { RawLine(it) } }
            .toList()
        val years = assignYears(raw)
        val stamped = raw.mapIndexedNotNull { i, line ->
            runCatching { LocalDateTime.of(years[i], line.month, line.day, line.hour, line.minute, line.second) }
                .getOrNull()?.let { it to line.body }
        }
        val times = fixClockJumps(stamped.map { it.first })
        return stamped.mapIndexed { i, (_, body) -> StampedLine(times[i], body) }
    }

    /** Lines earlier than a line before them get the time of the next good line (or the last good one, at the end). */
    private fun fixClockJumps(times: List<LocalDateTime>): List<LocalDateTime> {
        var latest: LocalDateTime? = null
        val bad = BooleanArray(times.size) { i ->
            val t = times[i]
            (latest?.let { t.isBefore(it) } ?: false).also { if (!it) latest = t }
        }
        val fixed = times.toMutableList()
        var nextGood: LocalDateTime? = null
        for (i in times.indices.reversed()) {
            if (bad[i]) {
                fixed[i] = nextGood ?: times.subList(0, i).filterIndexed { j, _ -> !bad[j] }.last()
            } else {
                nextGood = times[i]
            }
        }
        return fixed
    }

    private fun assignYears(raw: List<RawLine>): IntArray {
        val years = IntArray(raw.size)
        if (raw.isEmpty()) return years
        val last = raw.last()
        var year = now.year
        val lastAt = runCatching { LocalDateTime.of(year, last.month, last.day, last.hour, last.minute, last.second) }.getOrNull()
        if (lastAt != null && lastAt.isAfter(now.plusDays(1))) year--
        years[raw.lastIndex] = year
        for (i in raw.lastIndex - 1 downTo 0) {
            if (raw[i].month - raw[i + 1].month > YEAR_WRAP_MONTHS) year--
            years[i] = year
        }
        return years
    }

    private class RawLine(m: MatchResult) {
        val month = m.groupValues[1].toInt()
        val day = m.groupValues[2].toInt()
        val hour = m.groupValues[3].toInt()
        val minute = m.groupValues[4].toInt()
        val second = m.groupValues[5].toInt()
        val body = m.groupValues[6]
    }

    private companion object {
        /** A month jump bigger than this, reading backward, is a new year (December before January), not a bad clock. */
        const val YEAR_WRAP_MONTHS = 6
        val LINE = Regex("""^(\d{2})-(\d{2}) (\d{2}):(\d{2}):(\d{2}) (.*)$""")
    }
}
