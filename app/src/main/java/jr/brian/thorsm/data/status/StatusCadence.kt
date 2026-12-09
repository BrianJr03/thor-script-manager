package jr.brian.thorsm.data.status

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Light running checks for the scripts that aren't on screen: a round right away, then one every [intervalMs], or
 * sooner when nudged. A check that can't tell keeps the last good answer until [staleMs] has passed since it; after
 * that the script's state is unknown (null).
 *
 * [check] answers for one script id (null when it can't tell). [now] is a monotonic clock in milliseconds.
 */
class StatusCadence(
    private val check: suspend (String) -> Boolean?,
    private val now: () -> Long,
    private val intervalMs: Long = INTERVAL_MS,
    private val staleMs: Long = STALE_MS,
    private val nudgeGraceMs: Long = NUDGE_GRACE_MS,
) {
    // Kept across watches, so a script checked before a switch still has its answer after it.
    private val lastGood = ConcurrentHashMap<String, GoodCheck>()

    /**
     * Checks [ids] until the collector stops, and emits what is known of each after every round. A nudge from [nudges]
     * starts the next round early, unless the last round started less than [nudgeGraceMs] before it: that round's
     * answers are fresh (the panel coming back both restarts the watch and nudges).
     */
    fun watch(ids: List<String>, nudges: Flow<Unit>): Flow<Map<String, Boolean?>> = channelFlow {
        val pending = Channel<Unit>(Channel.CONFLATED)
        launch { nudges.collect { pending.trySend(Unit) } }
        while (true) {
            val started = now()
            ids.forEach { id -> check(id)?.let { lastGood[id] = GoodCheck(it, now()) } }
            send(known(ids))
            waitForNextRound(started, pending)
        }
    }

    /** What is known of [ids] now: each one's last good answer, or null when there's none from the last [staleMs]. */
    fun known(ids: List<String>): Map<String, Boolean?> {
        val at = now()
        return ids.associateWith { id -> lastGood[id]?.takeIf { at - it.atMs < staleMs }?.running }
    }

    private suspend fun waitForNextRound(started: Long, pending: ReceiveChannel<Unit>) {
        while (true) {
            val left = started + intervalMs - now()
            if (left <= 0) return
            withTimeoutOrNull(left) { pending.receive() } ?: return
            if (now() - started >= nudgeGraceMs) return
        }
    }

    private data class GoodCheck(val running: Boolean, val atMs: Long)

    companion object {
        /** How often the scripts that aren't shown are checked. */
        const val INTERVAL_MS = 45_000L

        /** With no good check for this long, a script's state is unknown. */
        const val STALE_MS = 90_000L

        /** A nudge this soon after a round started is answered by that round. */
        const val NUDGE_GRACE_MS = 3_000L
    }
}
