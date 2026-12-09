package jr.brian.thorsm.data.script

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * dropcache_status.txt, rewritten by every dropcache_ctl.sh command:
 * line 1 `AYNRAMSCRIPT`, line 2 `<yyyy-MM-dd HH:mm:ss>  <what just happened>`, line 3 `autostart: on|off`, then the
 * last 25 lines of the log after `Last lines of the log:`.
 */
data class StatusFile(
    val time: LocalDateTime?,
    val state: String,
    val autostart: Boolean?,
    val logTail: String,
) {
    /** The last command was a start that came up (`running (pid N), plus|basic`). */
    val isRunningState: Boolean get() = state.startsWith(RUNNING_PREFIX)

    /**
     * `plus` or `basic` from a running state, else null: the word after `), `, up to the next `.` or `,`. AynRamScript
     * 8.5 and later go on after it (`running (pid N), plus. Watching <apps>, autostart on`).
     */
    val mode: String? get() = if (isRunningState) MODE.find(state)?.groupValues?.get(1) else null

    companion object {
        private const val RUNNING_PREFIX = "running"
        private const val LOG_MARKER = "Last lines of the log:"
        private const val AUTOSTART_PREFIX = "autostart:"
        private val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        private val MODE = Regex("""^running \([^)]*\), ([^.,\s]+)""")
        private val LINE_2 = Regex("""^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})\s+(.*)$""")

        fun parse(text: String): StatusFile? {
            val lines = text.lines().map { it.trimEnd('\r') }
            val second = lines.getOrNull(1) ?: return null
            val m = LINE_2.matchEntire(second) ?: return null
            val time = runCatching { LocalDateTime.parse(m.groupValues[1], FORMAT) }.getOrNull()
            val autostart = lines.getOrNull(2)
                ?.takeIf { it.startsWith(AUTOSTART_PREFIX) }
                ?.removePrefix(AUTOSTART_PREFIX)?.trim()
                ?.let { it == "on" }
            val marker = lines.indexOfFirst { it.trim() == LOG_MARKER }
            val tail = if (marker >= 0) lines.drop(marker + 1).joinToString("\n").trim() else ""
            return StatusFile(time, m.groupValues[2].trim(), autostart, tail)
        }
    }
}
