package jr.brian.thorsm.domain

import kotlin.math.roundToLong

/** About how long a command takes, rounded for showing: [amount] of [scale]. */
data class CommandEstimate(val amount: Int, val scale: Scale) {
    enum class Scale { SECONDS, MINUTES }

    companion object {
        /** Runs shorter than this aren't worth an estimate, and aren't kept. */
        const val MIN_RECORDED_MS = 2_000L

        /** How many of a command's last runs the estimate looks at. */
        const val KEPT_RUNS = 5

        private const val SECOND_MS = 1_000L
        private const val MINUTE_S = 60L
        private const val EXACT_BELOW_S = 10L
        private const val STEP_S = 5L

        /** [durationsMs] with [newMs] added, the last [KEPT_RUNS] only; unchanged when [newMs] is too short to keep. */
        fun recorded(durationsMs: List<Long>, newMs: Long): List<Long> =
            if (newMs < MIN_RECORDED_MS) durationsMs else (durationsMs + newMs).takeLast(KEPT_RUNS)

        /** The median of [durationsMs], or null when there are none. */
        fun medianMs(durationsMs: List<Long>): Long? {
            if (durationsMs.isEmpty()) return null
            val sorted = durationsMs.sorted()
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
        }

        /**
         * [ms] rounded for showing: whole seconds under 10 s, the nearest 5 s under a minute, else the nearest minute.
         * Null under [MIN_RECORDED_MS].
         */
        fun of(ms: Long?): CommandEstimate? {
            if (ms == null || ms < MIN_RECORDED_MS) return null
            val seconds = (ms.toDouble() / SECOND_MS).roundToLong()
            if (seconds < EXACT_BELOW_S) return CommandEstimate(seconds.toInt(), Scale.SECONDS)
            val stepped = (seconds.toDouble() / STEP_S).roundToLong() * STEP_S
            if (stepped < MINUTE_S) return CommandEstimate(stepped.toInt(), Scale.SECONDS)
            return CommandEstimate((seconds.toDouble() / MINUTE_S).roundToLong().toInt(), Scale.MINUTES)
        }
    }
}
