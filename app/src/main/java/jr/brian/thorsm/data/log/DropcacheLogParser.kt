package jr.brian.thorsm.data.log

import java.time.LocalDateTime

/**
 * Parses AynRamScript's log (dropcache_log.txt, the `== log` part of dropcache_report.txt, or the last lines in
 * dropcache_status.txt) into [LogEvent]s and [ScriptSession]s. Pure Kotlin, no Android types.
 *
 * Log lines start with `MM-dd HH:mm:ss` and have no year. Years are assigned backward from [now]: the last line is in
 * [now]'s year (or the year before, if that would put it in the future), and each step back across a new year
 * (December before January) moves one year back.
 *
 * A handheld that boots before its clock syncs logs a few lines with a wrong date (seen on a Thor: `10-03` lines among
 * December ones). Such a line, which goes back in time, takes the time of the next line with a good clock (the same
 * boot once the clock synced), so sessions stay in order and don't stretch back to the previous boot.
 */
class DropcacheLogParser(private val now: LocalDateTime = LocalDateTime.now()) {

    fun parse(text: String): ParsedLog {
        val events = parseEvents(text)
        return ParsedLog(events, sessions(events))
    }

    fun parseEvents(text: String): List<LogEvent> {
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
        return stamped.mapIndexed { i, (_, body) -> parseBody(times[i], body) }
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

    private fun parseBody(time: LocalDateTime, body: String): LogEvent {
        START.matchEntire(body)?.let { m ->
            val fields = keyValues(m.groupValues[3])
            return LogEvent.Start(
                time = time,
                version = m.groupValues[1],
                tuning = m.groupValues[2].ifEmpty { null },
                plus = fields["plus"]?.let { it == "1" },
                zone = fields["zone"],
                restore = fields["restore"]?.let { it == "1" },
                pid = fields["pid"]?.toIntOrNull(),
            )
        }
        STOPPED.matchEntire(body)?.let { m ->
            return LogEvent.Stopped(time, m.groupValues[1].toIntOrNull())
        }
        // 8.8: a swipe on the notification ends the script with this line and no `stopped` after it.
        if (body == SWIPED_AWAY) return LogEvent.Stopped(time, null)
        if (body.startsWith(HB_PREFIX)) parseHeartbeat(time, body)?.let { return it }
        DROP.matchEntire(body)?.let { m ->
            val g = m.groupValues
            return LogEvent.Drop(
                time = time,
                rule = g[1],
                freeBeforeKb = g[2].toLong(),
                freeAfterKb = g[3].toLong(),
                cacheBeforeKb = g[4].toLong(),
                cacheAfterKb = g[5].toLong(),
                psiFull10 = g[6].toDouble(),
                normalFreeKb = DROP_NORMAL_FREE.find(g[7])?.groupValues?.get(1)?.toLongOrNull(),
                poolsKb = DROP_POOLS.find(g[7])?.groupValues?.get(1)?.toLongOrNull(),
            )
        }
        APP_STARTED.matchEntire(body)?.let { m ->
            val name = m.groupValues[1]
            return LogEvent.AppStarted(
                time = time,
                app = packageOf(name),
                process = processSuffixOf(name),
                pid = m.groupValues[2].toInt(),
                plus = parsePlus(m.groupValues[3]),
            )
        }
        APP_CLOSED.matchEntire(body)?.let { m ->
            return LogEvent.AppClosed(time, packageOf(m.groupValues[1]), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        RETRY.matchEntire(body)?.let { m ->
            return LogEvent.RestoreRetry(time, m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
        PLUS_RUN.matchEntire(body)?.let { m ->
            parsePlus(m.groupValues[2])?.let { return LogEvent.PlusRun(time, m.groupValues[1], it) }
        }
        return LogEvent.Other(time, body)
    }

    /**
     * `hb free 7777688kB filecache 3222320kB psi_full10 0.00 stall 0ms ...`: key/value pairs after `hb`. 9.1 adds
     * `pools <n>kB`, or `pools unknown`, which reads as null.
     */
    private fun parseHeartbeat(time: LocalDateTime, body: String): LogEvent.Heartbeat? {
        val tokens = body.removePrefix(HB_PREFIX).trim().split(WHITESPACE)
        val fields = HashMap<String, String>()
        var i = 0
        while (i + 1 < tokens.size) {
            fields[tokens[i]] = tokens[i + 1]
            i += 2
        }
        fun num(key: String): String? = fields[key]?.trimEnd('B', 'k', 'm', 's')
        return LogEvent.Heartbeat(
            time = time,
            freeKb = num("free")?.toLongOrNull() ?: return null,
            fileCacheKb = num("filecache")?.toLongOrNull() ?: return null,
            psiFull10 = num("psi_full10")?.toDoubleOrNull() ?: return null,
            stallMs = num("stall")?.toLongOrNull(),
            drops = num("drops")?.toIntOrNull(),
            offlineBlocks = num("offline_blocks")?.toIntOrNull(),
            normalFreeKb = num("normal_free")?.toLongOrNull(),
            ioSome10 = num("io_some10")?.toDoubleOrNull(),
            poolsKb = num("pools")?.toLongOrNull(),
        )
    }

    /** The plus result after `started (pid N):`. 8.2+ logs Normal and Movable; older versions only Movable. */
    private fun parsePlus(text: String): PlusResult? {
        if (!text.contains("onlined")) return null
        val normal = ONLINED_NORMAL.find(text)?.groupValues?.get(1)?.toInt() ?: 0
        val movable = (ONLINED_MOVABLE_NEW.find(text) ?: ONLINED_MOVABLE_OLD.find(text))?.groupValues?.get(1)?.toInt() ?: 0
        val moved = MOVED.find(text)
        return PlusResult(
            onlinedNormal = normal,
            onlinedMovable = movable,
            moved = moved?.groupValues?.get(1)?.toInt() ?: 0,
            refused = moved?.groupValues?.get(2)?.toInt() ?: 0,
            offlineNow = OFFLINE_NOW.find(text)?.groupValues?.get(1)?.toInt(),
        )
    }

    fun sessions(events: List<LogEvent>): List<ScriptSession> {
        val sessions = mutableListOf<ScriptSession>()
        var current = mutableListOf<LogEvent>()
        fun close(stopped: Boolean) {
            if (current.isNotEmpty()) sessions += buildSession(current, stopped)
            current = mutableListOf()
        }
        for (event in events) {
            when (event) {
                is LogEvent.Start -> {
                    close(stopped = false)
                    current += event
                }
                is LogEvent.Stopped -> {
                    current += event
                    close(stopped = true)
                }
                else -> current += event
            }
        }
        close(stopped = false)
        return sessions
    }

    private fun buildSession(events: List<LogEvent>, stopped: Boolean): ScriptSession {
        val samples = mutableListOf<MemSample>()
        val apps = mutableListOf<AppSession>()
        var open: LogEvent.AppStarted? = null
        for (event in events) {
            when (event) {
                is LogEvent.Heartbeat -> samples += MemSample(
                    event.time, event.freeKb, event.fileCacheKb, event.psiFull10, event.normalFreeKb,
                )
                is LogEvent.Drop -> {
                    samples += MemSample(event.time, event.freeBeforeKb, event.cacheBeforeKb, event.psiFull10, event.normalFreeKb)
                    samples += MemSample(event.time, event.freeAfterKb, event.cacheAfterKb, null, null)
                }
                is LogEvent.AppStarted -> {
                    // The same pid logged again means the script restarted while the app stayed open. The app is
                    // the package, so `pkg` and `pkg:game` count as the same app here.
                    if (open == null || open.pid != event.pid || open.app != event.app) {
                        open?.let { apps += AppSession(it.app, it.pid, it.time, event.time, closedByLog = false) }
                        open = event
                    }
                }
                is LogEvent.AppClosed -> {
                    open?.let { apps += AppSession(it.app, it.pid, it.time, event.time, closedByLog = true) }
                    open = null
                }
                else -> Unit
            }
        }
        val lastTime = events.last().time
        open?.let { apps += AppSession(it.app, it.pid, it.time, if (stopped) lastTime else null, closedByLog = false) }
        return ScriptSession(
            start = events.first() as? LogEvent.Start,
            firstTime = events.first().time,
            lastTime = lastTime,
            stopped = stopped,
            events = events,
            samples = samples,
            appSessions = apps,
        )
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
        const val HB_PREFIX = "hb "
        const val PROCESS_SEPARATOR = ':'
        /** A month jump bigger than this, reading backward, is a new year (December before January), not a bad clock. */
        const val YEAR_WRAP_MONTHS = 6
        val WHITESPACE = Regex("\\s+")
        val LINE = Regex("""^(\d{2})-(\d{2}) (\d{2}):(\d{2}):(\d{2}) (.*)$""")
        val START = Regex("""^start v(\S+)(?: ([A-Za-z0-9]+)(?= |$))?(.*)$""")
        const val SWIPED_AWAY = "closed (notification swiped away)"
        val STOPPED = Regex("""^stopped(?: \(pid (\d+)\))?$""")
        /** The fields after `psi_full10` are read from the rest of the line: 9.1 puts `pools` before `normal_free`. */
        val DROP = Regex(
            """^drop\((\w+)\): free (\d+)kB -> (\d+)kB\s+filecache (\d+)kB -> (\d+)kB\s+psi_full10 ([\d.]+)(.*)$""",
        )
        val DROP_NORMAL_FREE = Regex("""(?:^|\s)normal_free (\d+)kB""")
        /** `pools <n>kB`. `pools unknown` (the kernel doesn't show it) doesn't match and reads as null. */
        val DROP_POOLS = Regex("""(?:^|\s)pools (\d+)kB""")
        val APP_STARTED = Regex("""^(\S+) started \(pid (\d+)\)(.*)$""")
        val APP_CLOSED = Regex("""^(\S+) closed: put (\d+) blocks back in Movable \((\d+) refused.*$""")
        val RETRY = Regex("""^retry: put (\d+) more blocks back in Movable \((\d+) still in Normal\).*$""")
        val PLUS_RUN = Regex("""^([^:]+): (onlined .*)$""")
        val ONLINED_NORMAL = Regex("""onlined (\d+) blocks as Normal""")
        val ONLINED_MOVABLE_NEW = Regex("""and (\d+) as Movable""")
        val ONLINED_MOVABLE_OLD = Regex("""onlined (\d+) blocks as Movable""")
        val MOVED = Regex("""moved (\d+) from Movable to Normal \((\d+) refused\)""")
        val OFFLINE_NOW = Regex("""offline now (\d+)""")
        val KEY_VALUE = Regex("""(\w+)=(\S*)""")

        /**
         * 9.1 logs the process name, which for a game in a second process is the package with a suffix
         * (`dev.nxnative.android.peanuts:game`). The package is the part before the first `:`.
         */
        fun packageOf(processName: String): String = processName.substringBefore(PROCESS_SEPARATOR)

        /** The suffix after the first `:` (`game`), or null for a process named like its package. */
        fun processSuffixOf(processName: String): String? =
            processName.substringAfter(PROCESS_SEPARATOR, missingDelimiterValue = "").ifEmpty { null }

        fun keyValues(text: String): Map<String, String> =
            KEY_VALUE.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }
}

data class ParsedLog(val events: List<LogEvent>, val sessions: List<ScriptSession>)
