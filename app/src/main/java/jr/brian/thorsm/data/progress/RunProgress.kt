package jr.brian.thorsm.data.progress

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.snapshots.SnapshotIds

/** The long commands that write their progress, by the word SaveScript writes for each. */
enum class RunCommand(val word: String) {
    NOW("now"),
    RESTORE("restore"),
    MOVE("move"),
    EXPORT("export"),
    IMPORT("import"),
    APP_BACKUP("appbackup"),
    APP_RESTORE("apprestore");

    /** Its subject is an app's package rather than an emulator. */
    val appSubject: Boolean get() = this == APP_BACKUP || this == APP_RESTORE

    companion object {
        fun of(word: String): RunCommand? = entries.firstOrNull { it.word == word }
    }
}

/** What [RunProgress.done] and [RunProgress.total] count. */
enum class ProgressUnit(val word: String) {
    BYTES("bytes"),
    FILES("files"),

    /** No count: the phase alone. */
    NONE("-");

    companion object {
        /** An unknown unit counts as none, so a newer one never shows as bytes. */
        fun of(word: String): ProgressUnit = entries.firstOrNull { it.word == word } ?: NONE
    }
}

/** The phase words ThorSM acts on; the others are only shown. */
object RunPhases {
    const val DONE = "done"
    const val FAILED = "failed"

    /** The safety snapshot or backup taken first; the message holds its own phase. */
    const val PREBACKUP = "prebackup"

    /** The message of a run stopped by a signal. */
    const val STOPPED = "stopped"
}

/**
 * One line of savescript_progress.txt: [command] run by process [pid] on [subject] (an emulator or a package; null
 * until known), snapshot or backup [id] (null until known), at [phase], [done] of [total] [unit] (total 0: not known),
 * emulator [part] of [parts] (`now all`), and once it ended its [exit] code. [message] is the status line on the last
 * line, or the inner phase during [RunPhases.PREBACKUP].
 */
data class RunProgress(
    /** Seconds since 1970, from the device's clock when SaveScript wrote the line. */
    val time: Long,
    val version: String,
    val pid: Int,
    val command: RunCommand,
    val subject: String?,
    val id: String?,
    val phase: String,
    val done: Long,
    val total: Long,
    val unit: ProgressUnit = ProgressUnit.BYTES,
    val part: Int = 1,
    val parts: Int = 1,
    /** Null while it runs. */
    val exit: Int? = null,
    val message: String? = null,
) {
    /** It wrote its last line (done or failed). */
    val finished: Boolean get() = exit != null

    val succeeded: Boolean get() = exit == SUCCESS

    /** It was stopped by a signal. */
    val stopped: Boolean get() = finished && !succeeded && message == RunPhases.STOPPED

    /** How far the phase is, 0 to 1; null without a count. */
    val fraction: Float? get() = if (total > 0 && unit != ProgressUnit.NONE) (done.toFloat() / total).coerceIn(0f, 1f) else null

    /** The safety snapshot's own phase while one is taken first; null otherwise. */
    val innerPhase: String? get() = message?.takeIf { phase == RunPhases.PREBACKUP && !finished && PHASE.matches(it) }

    /** The same count goes on: the same part, total and unit (an app backup's total is the whole run, across phases). */
    fun sameStretch(other: RunProgress): Boolean = part == other.part && total == other.total && unit == other.unit

    internal companion object {
        const val SUCCESS = 0
        val PHASE = Regex("""[a-z][a-z0-9_]{0,31}""")
    }
}

/**
 * Reads savescript_progress.txt (savescript_progress.sh, save-script docs/progress.md). One tab separated line:
 * `PROGRESS <time> <version> <pid> <command> <subject> <id> <phase> <done> <total> <unit> <part> <exit> [<message>]`.
 * CRs are dropped. Null when the line isn't one: another first word, a command ThorSM doesn't know, or a number,
 * name or id that isn't valid.
 */
object RunProgressParser {
    private const val FIRST_WORD = "PROGRESS"
    private const val FIELDS = 13
    private const val NONE = "-"
    private val WHOLE_NUMBER = Regex("""\d{1,18}""")
    private val PID = Regex("""[1-9]\d{0,8}""")
    private val EXIT = Regex("""\d{1,3}""")
    private val PART = Regex("""([1-9]\d{0,3})/([1-9]\d{0,3})""")

    /** A package or an emulator id: letters, digits, `.`, `_` and `-`. */
    private val SUBJECT = Regex("""[A-Za-z0-9._-]{1,255}""")

    fun parse(text: String): RunProgress? {
        val f = text.split('\n').map { it.removeSuffix("\r") }.firstOrNull { it.isNotBlank() }?.split('\t') ?: return null
        if (f.size < FIELDS || f[0] != FIRST_WORD) return null
        val command = RunCommand.of(f[4]) ?: return null
        if (listOf(f[1], f[8], f[9]).any { !WHOLE_NUMBER.matches(it) } || !PID.matches(f[3])) return null
        if (!RunProgress.PHASE.matches(f[7])) return null
        val subject = f[5].takeIf { it != NONE }
        if (subject != null && (!SUBJECT.matches(subject) || !ShellSafe.isSafeName(subject))) return null
        val exit = f[12].takeIf { it != NONE }
        if (exit != null && !EXIT.matches(exit)) return null
        val part = PART.matchEntire(f[11])?.groupValues
        return RunProgress(
            time = f[1].toLong(),
            version = f[2],
            pid = f[3].toInt(),
            command = command,
            subject = subject,
            id = f[6].takeIf { it != NONE && SnapshotIds.isValid(it) },
            phase = f[7],
            done = f[8].toLong(),
            total = f[9].toLong(),
            unit = ProgressUnit.of(f[10]),
            part = part?.get(1)?.toInt() ?: 1,
            parts = part?.get(2)?.toInt() ?: 1,
            exit = exit?.toInt(),
            message = f.drop(FIELDS).joinToString("\t").takeIf { it.isNotBlank() },
        )
    }
}

/** About how long a run has left, from two progress readings of the same stretch. */
object RunEta {
    /** Readings closer together than this say too little about the speed. */
    const val MIN_SECONDS = 5L

    /**
     * Seconds left at the speed from [first] to [last]; null until they are [MIN_SECONDS] apart, while nothing was
     * done in between, without a total, or when they count different things ([RunProgress.sameStretch]).
     */
    fun secondsLeft(first: RunProgress, last: RunProgress): Long? {
        val seconds = last.time - first.time
        val done = last.done - first.done
        if (seconds < MIN_SECONDS || done <= 0 || last.fraction == null || !first.sameStretch(last)) return null
        val left = (last.total - last.done).coerceAtLeast(0L)
        return (left.toDouble() * seconds / done).toLong()
    }
}
