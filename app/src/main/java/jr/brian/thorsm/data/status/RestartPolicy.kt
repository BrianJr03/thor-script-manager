package jr.brian.thorsm.data.status

import jr.brian.thorsm.domain.RunState
import java.util.concurrent.ConcurrentHashMap

/**
 * When the status check starts a script again by itself: its switch is on, it stopped unexpectedly, and it wasn't
 * started again in the last [minGapMs], so a script that keeps dying isn't started over and over. [now] is a monotonic
 * clock in milliseconds.
 */
class RestartPolicy(private val now: () -> Long, private val minGapMs: Long = MIN_GAP_MS) {
    private val lastRestart = ConcurrentHashMap<String, Long>()

    /** True when [profileId] should be started again now; the restart then counts toward its gap. */
    fun shouldRestart(profileId: String, state: RunState?, enabled: Boolean): Boolean {
        if (!enabled || state != RunState.STOPPED_UNEXPECTEDLY) return false
        val at = now()
        val last = lastRestart[profileId]
        if (last != null && at - last < minGapMs) return false
        lastRestart[profileId] = at
        return true
    }

    companion object {
        /** At most one automatic restart per script in this long. */
        const val MIN_GAP_MS = 5 * 60_000L
    }
}
