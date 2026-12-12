package jr.brian.thorsm.ui.performance

import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.script.ProcessSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

/** One reading of the script's use, at [x] seconds of device uptime. [cpuPercent] is null for the first reading of a run. */
data class UsagePoint(val x: Long, val cpuPercent: Float?, val rssKb: Long)

/** What the script's use card shows: recent readings, oldest first, within [ScriptUsage.WINDOW_SECONDS]. */
data class ScriptUsage(
    /** A reading came in (or failed); before that the card says it is reading. */
    val loaded: Boolean = false,
    /** Root couldn't be reached for the last reading. */
    val failed: Boolean = false,
    val running: Boolean = false,
    val processes: Int = 0,
    val points: List<UsagePoint> = emptyList(),
    /** The last reading, the baseline for the next CPU %. */
    val last: ProcessSample? = null,
) {
    /** The latest CPU %, when the script runs and two readings of this run came in. */
    val cpuPercent: Float? get() = if (running) points.lastOrNull()?.cpuPercent else null

    /** The latest resident memory in kB, when the script runs. */
    val rssKb: Long? get() = if (running) points.lastOrNull()?.rssKb else null

    /** [sample] added: a point when the script runs, older points past the window dropped. */
    fun next(sample: ProcessSample): ScriptUsage {
        val now = sample.uptimeSeconds
        val rss = sample.rssKb
        val added = if (now != null && rss != null && sample.running) {
            points + UsagePoint(now.roundToLong(), cpuPercent(last, sample), rss)
        } else {
            points
        }
        val newest = now?.roundToLong() ?: added.lastOrNull()?.x
        val kept = if (newest == null) added else added.filter { it.x > newest - WINDOW_SECONDS && it.x <= newest }
        return ScriptUsage(loaded = true, failed = false, running = sample.running, processes = sample.processes, points = kept, last = sample)
    }

    /** The reading failed: the chart stays, the card says why. */
    fun failed(): ScriptUsage = copy(loaded = true, failed = true, running = false)

    companion object {
        /** How much history the charts keep. */
        const val WINDOW_SECONDS = 5 * 60L

        /** How often the script is read while Performance is on screen. */
        const val POLL_MS = 3_000L

        /** A longer stretch between points breaks the line: the script stopped, or Performance was closed. */
        const val MAX_GAP_SECONDS = 10L

        private const val PERCENT = 100f

        /**
         * The share of the whole device (every core) the script used between [before] and [after], 0 to 100. Null when
         * there is no baseline: the first reading, a restart (another pid), a stop, a clock that didn't move, or CPU
         * time that went down (a process left the tree without its parent waiting for it).
         */
        fun cpuPercent(before: ProcessSample?, after: ProcessSample): Float? {
            if (before == null || !before.running || !after.running || before.pid != after.pid) return null
            val start = before.uptimeSeconds ?: return null
            val end = after.uptimeSeconds ?: return null
            val ticksBefore = before.cpuTicks ?: return null
            val ticksAfter = after.cpuTicks ?: return null
            val seconds = end - start
            val ticks = ticksAfter - ticksBefore
            if (seconds <= 0.0 || ticks < 0) return null
            val busySeconds = ticks.toDouble() / after.clockTicks
            return (busySeconds / seconds / after.cpus * PERCENT).toFloat().coerceIn(0f, PERCENT)
        }
    }
}

/**
 * Reads the script's use every [pollMs] while anything collects [usage] (Performance or the bottom screen showing it)
 * and never otherwise, keeping [ScriptUsage]'s rolling window. One per script ([ScriptUsageMonitors]), so two screens
 * share one poll and the same readings.
 */
class ScriptUsageMonitor(
    private val read: suspend () -> Result<ProcessSample>,
    scope: CoroutineScope,
    private val pollMs: Long = ScriptUsage.POLL_MS,
) {
    private val _usage = MutableStateFlow(ScriptUsage())
    val usage: StateFlow<ScriptUsage> = _usage.asStateFlow()

    init {
        scope.launch {
            _usage.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { watched ->
                while (watched) {
                    read().fold(
                        onSuccess = { sample -> _usage.update { it.next(sample) } },
                        onFailure = { e ->
                            // Once per stretch of failures, not every few seconds.
                            if (!_usage.value.failed) AppLog.w(TAG, e) { "cannot read the script's process stats" }
                            _usage.update { it.failed() }
                        },
                    )
                    delay(pollMs)
                }
            }
        }
    }

    private companion object {
        const val TAG = "ScriptUsageMonitor"
    }
}
