package jr.brian.thorsm.data.log

import java.time.Duration
import java.time.LocalDateTime

/** One parsed line of dropcache_log.txt. Every event carries the line's timestamp. */
sealed interface LogEvent {
    val time: LocalDateTime

    /** `start v8.3 16gb plus=1 zone=normal restore=1 ... pid=28149`. Older versions leave out the tuning and flags. */
    data class Start(
        override val time: LocalDateTime,
        val version: String,
        val tuning: String?,
        val plus: Boolean?,
        val zone: String?,
        val restore: Boolean?,
        val pid: Int?,
    ) : LogEvent

    /** `stopped`, `stopped (pid N)`, or 8.8's `closed (notification swiped away)`. */
    data class Stopped(override val time: LocalDateTime, val pid: Int?) : LogEvent

    /** The once-a-minute `hb ...` line. Fields that older versions don't log are null ([poolsKb] is new in 9.1). */
    data class Heartbeat(
        override val time: LocalDateTime,
        val freeKb: Long,
        val fileCacheKb: Long,
        val psiFull10: Double,
        val stallMs: Long?,
        val drops: Int?,
        val offlineBlocks: Int?,
        val normalFreeKb: Long?,
        val ioSome10: Double?,
        val poolsKb: Long?,
    ) : LogEvent

    /**
     * `drop(cache|low|floor): free X -> Y filecache A -> B psi_full10 P normal_free N`. 9.1 adds `pools Q` before
     * `normal_free`; [poolsKb] is null for `pools unknown` and for older versions.
     */
    data class Drop(
        override val time: LocalDateTime,
        val rule: String,
        val freeBeforeKb: Long,
        val freeAfterKb: Long,
        val cacheBeforeKb: Long,
        val cacheAfterKb: Long,
        val psiFull10: Double,
        val normalFreeKb: Long?,
        val poolsKb: Long?,
    ) : LogEvent {
        val freedKb: Long get() = freeAfterKb - freeBeforeKb
    }

    /**
     * `<app> started (pid N)`, with the plus result when plus is on. 9.1 logs the process name: for a game in a second
     * process (`dev.nxnative.android.peanuts:game`), [app] is the package and [process] the suffix (`game`).
     */
    data class AppStarted(
        override val time: LocalDateTime,
        val app: String,
        val process: String?,
        val pid: Int,
        val plus: PlusResult?,
    ) : LogEvent

    /** Plus ran without an app start, e.g. `back after 412 s: onlined ...`. */
    data class PlusRun(override val time: LocalDateTime, val reason: String, val plus: PlusResult) : LogEvent

    /** `<app> closed: put N blocks back in Movable (M refused ...)`. [app] is the package, as in [AppStarted]. */
    data class AppClosed(override val time: LocalDateTime, val app: String, val restored: Int, val refused: Int) : LogEvent

    /** `retry: put N more blocks back in Movable (M still in Normal)`. */
    data class RestoreRetry(override val time: LocalDateTime, val restored: Int, val left: Int) : LogEvent

    /** Any other timestamped line (ram, lmkd line, notes, failures). Kept for the raw view. */
    data class Other(override val time: LocalDateTime, val text: String) : LogEvent
}

/** What one plus pass did: blocks switched on, and blocks moved from Movable to Normal. */
data class PlusResult(
    val onlinedNormal: Int,
    val onlinedMovable: Int,
    val moved: Int,
    val refused: Int,
    val offlineNow: Int?,
) {
    val onlined: Int get() = onlinedNormal + onlinedMovable
}

/** One memory reading for the charts: a heartbeat, or the before/after values of a drop. */
data class MemSample(
    val time: LocalDateTime,
    val freeKb: Long,
    val fileCacheKb: Long,
    val psiFull10: Double?,
    val normalFreeKb: Long?,
)

/** A watched app from `started` until `closed`, the next start of the script, or the end of the session. */
data class AppSession(
    val app: String,
    val pid: Int,
    val start: LocalDateTime,
    val end: LocalDateTime?,
    val closedByLog: Boolean,
)

/**
 * One run of the script, from a `start` line to `stopped` (or to the next `start`, or to the end of the log while it is
 * still running). A log that begins mid-run gets a session with [start] = null.
 */
data class ScriptSession(
    val start: LogEvent.Start?,
    val firstTime: LocalDateTime,
    val lastTime: LocalDateTime,
    val stopped: Boolean,
    val events: List<LogEvent>,
    val samples: List<MemSample>,
    val appSessions: List<AppSession>,
) {
    val drops: List<LogEvent.Drop> get() = events.filterIsInstance<LogEvent.Drop>()
    val summary: SessionSummary by lazy { SessionSummary.of(this) }
}

data class SessionSummary(
    val duration: Duration,
    val dropCount: Int,
    val freedKb: Long,
    val minFreeKb: Long?,
    val peakPsiFull10: Double?,
    val blocksOnlined: Int,
    val blocksMoved: Int,
    val blocksRestored: Int,
) {
    companion object {
        fun of(session: ScriptSession): SessionSummary {
            val plusResults = session.events.mapNotNull {
                when (it) {
                    is LogEvent.AppStarted -> it.plus
                    is LogEvent.PlusRun -> it.plus
                    else -> null
                }
            }
            val restored = session.events.sumOf {
                when (it) {
                    is LogEvent.AppClosed -> it.restored
                    is LogEvent.RestoreRetry -> it.restored
                    else -> 0
                }
            }
            val drops = session.drops
            return SessionSummary(
                duration = Duration.between(session.firstTime, session.lastTime),
                dropCount = drops.size,
                freedKb = drops.sumOf { it.freedKb.coerceAtLeast(0) },
                minFreeKb = session.samples.minOfOrNull { it.freeKb },
                peakPsiFull10 = session.samples.mapNotNull { it.psiFull10 }.maxOrNull(),
                blocksOnlined = plusResults.sumOf { it.onlined },
                blocksMoved = plusResults.sumOf { it.moved },
                blocksRestored = restored,
            )
        }
    }
}
