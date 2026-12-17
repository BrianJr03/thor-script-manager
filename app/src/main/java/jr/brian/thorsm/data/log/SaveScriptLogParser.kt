package jr.brian.thorsm.data.log

import java.time.LocalDateTime

/** What a line in SaveScript's log says happened. */
enum class TimelineKind {
    /** `watch: started (pid N)` */
    STARTED,

    /** `stopped`: the watcher ended on a stop. */
    STOPPED,

    /** `watch: ended unexpectedly (pid N)` */
    ENDED_UNEXPECTEDLY,

    /** `open <emu>`: a watched emulator came to the front. */
    OPENED,

    /** `closed <emu>` */
    CLOSED,

    /** `backup <emu> snap= files= changed= bytes= reason=` */
    BACKUP,

    /** `appbackup <package> id= bytes= ...` */
    APP_BACKUP,

    /** `skip <emu> <why>`: nothing new to back up, or a game held back. */
    SKIPPED,

    /** `missing <emu> <what>`: no saves where the emulator keeps them. */
    MISSING,

    /** `unstable <emu>`: the saves kept changing while they were read. */
    UNSTABLE,

    /** `restore <emu> snap= pre= warn=` */
    RESTORE,

    /** `apprestore <package> id= ...` (its summary line) */
    APP_RESTORE,

    /** `move <src> <key> -> <dst> <dc> files= ...`: a save copied to another emulator. */
    MOVE,

    /** `sync <id> <key> <src> -> <dst> pre= files=`: a save sync group copied one app's save into the other. */
    SYNC,

    /** `skip sync <id> <dst> open`: a sync waits for its target app to close. */
    SYNC_WAITING,

    /** `warn sync <id> <key> conflict`: both apps of a sync group have new progress, so nothing was copied. */
    SYNC_CONFLICT,

    /** `export <emu> <snapshot> file= bytes=` */
    EXPORT,

    /** `import <emu> <snapshot> -> <target> <new id> ...` */
    IMPORT,

    /** `warn <text>` */
    WARNING,

    /** `error <text>` */
    ERROR,
}

/**
 * One event in SaveScript's log. [subject] is the emulator id or app package it's about (empty when none); [detail]
 * is the script's own words after it (a skip's reason, an error's message), or the target of a copy or import.
 */
data class TimelineEvent(
    val time: LocalDateTime,
    val kind: TimelineKind,
    val subject: String = "",
    val detail: String = "",
    /** The size of the snapshot, app backup or export file. */
    val bytes: Long? = null,
    val files: Int? = null,
    /** Why a backup ran ([BackupReason]). */
    val reason: String? = null,
    /**
     * The snapshot id of a backup, or the backup id of an app backup, as the snapshot list has it. For a sync, the
     * target's -presync snapshot; for a sync conflict, the group id.
     */
    val id: String? = null,
)

/** The reasons SaveScript logs for a backup (`reason=`). */
object BackupReason {
    const val MANUAL = "manual"
    const val CLOSE = "close"
    const val INTERVAL = "interval"
    const val PRE_RESTORE = "prerestore"
    const val PRE_MOVE = "premove"
    const val PRE_SYNC = "presync"
}

data class SaveScriptLog(val events: List<TimelineEvent>) {
    /** Snapshots and app backups, oldest first: the events that wrote a backup. */
    val backups: List<TimelineEvent> get() = events.filter { it.kind in BACKUP_KINDS && it.bytes != null }

    private companion object {
        val BACKUP_KINDS = setOf(TimelineKind.BACKUP, TimelineKind.APP_BACKUP)
    }
}

/**
 * Parses SaveScript's log (savescript_log.txt, or the last lines in savescript_status.txt) into [TimelineEvent]s, oldest
 * first. Lines it doesn't know (config notes, prunes, owner fixes, the watcher's own chatter) are left out. Pure Kotlin,
 * no Android types. Lines are stamped by [LogClock], which works out the year the log leaves out.
 */
class SaveScriptLogParser(private val now: LocalDateTime = LocalDateTime.now()) {

    fun parse(text: String): SaveScriptLog = SaveScriptLog(LogClock(now).stamp(text).mapNotNull { parseBody(it.time, it.body) })

    private fun parseBody(time: LocalDateTime, body: String): TimelineEvent? {
        when {
            STARTED.matches(body) -> return TimelineEvent(time, TimelineKind.STARTED)
            body == STOPPED -> return TimelineEvent(time, TimelineKind.STOPPED)
            ENDED.matches(body) -> return TimelineEvent(time, TimelineKind.ENDED_UNEXPECTEDLY)
        }
        val word = body.substringBefore(' ')
        val rest = body.substringAfter(' ', missingDelimiterValue = "")
        val subject = rest.substringBefore(' ')
        val after = rest.substringAfter(' ', missingDelimiterValue = "")
        // A word with nothing after it isn't one of the event lines (they all name an emulator, app or message).
        if (rest.isBlank()) return null
        return when (word) {
            OPEN -> TimelineEvent(time, TimelineKind.OPENED, subject).takeIf { after.isEmpty() }
            CLOSED -> TimelineEvent(time, TimelineKind.CLOSED, subject).takeIf { after.isEmpty() }
            BACKUP -> keyValues(after).let { f ->
                TimelineEvent(time, TimelineKind.BACKUP, subject, bytes = f[BYTES]?.toLongOrNull(), files = f[FILES]?.toIntOrNull(), reason = f[REASON], id = f[SNAP])
                    .takeIf { f.containsKey(SNAP) }
            }
            APP_BACKUP -> keyValues(after).let { f ->
                TimelineEvent(time, TimelineKind.APP_BACKUP, subject, bytes = f[BYTES]?.toLongOrNull(), id = f[ID]).takeIf { f.containsKey(ID) }
            }
            SKIP -> SYNC_WAITING_LINE.matchEntire(rest)?.let { TimelineEvent(time, TimelineKind.SYNC_WAITING, it.groupValues[1]) }
                ?: TimelineEvent(time, TimelineKind.SKIPPED, subject, after)
            MISSING -> TimelineEvent(time, TimelineKind.MISSING, subject, after)
            UNSTABLE -> TimelineEvent(time, TimelineKind.UNSTABLE, subject)
            RESTORE -> TimelineEvent(time, TimelineKind.RESTORE, subject).takeIf { keyValues(after).containsKey(SNAP) }
            // Only the summary line; apprestore also logs its steps (leftovers removed, APKs installed).
            APP_RESTORE -> TimelineEvent(time, TimelineKind.APP_RESTORE, subject).takeIf { after.startsWith("$ID=") }
            MOVE -> MOVE_LINE.matchEntire(rest)?.let { TimelineEvent(time, TimelineKind.MOVE, it.groupValues[1], it.groupValues[2], files = keyValues(rest)[FILES]?.toIntOrNull()) }
            SYNC -> SYNC_LINE.matchEntire(rest)?.let {
                val f = keyValues(rest)
                TimelineEvent(time, TimelineKind.SYNC, it.groupValues[1], it.groupValues[2], files = f[FILES]?.toIntOrNull(), id = f[PRE])
            }
            EXPORT -> keyValues(after).let { f ->
                TimelineEvent(time, TimelineKind.EXPORT, subject, bytes = f[BYTES]?.toLongOrNull()).takeIf { f.containsKey(BYTES) }
            }
            IMPORT -> IMPORT_LINE.matchEntire(rest)?.let { TimelineEvent(time, TimelineKind.IMPORT, it.groupValues[1], it.groupValues[2]) }
            WARN -> SYNC_CONFLICT_LINE.matchEntire(rest)?.let { TimelineEvent(time, TimelineKind.SYNC_CONFLICT, detail = it.groupValues[2], id = it.groupValues[1]) }
                ?: TimelineEvent(time, TimelineKind.WARNING, detail = rest)
            ERROR -> TimelineEvent(time, TimelineKind.ERROR, detail = rest)
            else -> null
        }
    }

    private companion object {
        val STARTED = Regex("""^watch: started(?: \(pid \d+\))?$""")
        const val STOPPED = "stopped"
        val ENDED = Regex("""^watch: ended unexpectedly(?: \(pid \d+\))?$""")
        const val OPEN = "open"
        const val CLOSED = "closed"
        const val BACKUP = "backup"
        const val APP_BACKUP = "appbackup"
        const val SKIP = "skip"
        const val MISSING = "missing"
        const val UNSTABLE = "unstable"
        const val RESTORE = "restore"
        const val APP_RESTORE = "apprestore"
        const val MOVE = "move"
        const val SYNC = "sync"
        const val EXPORT = "export"
        const val IMPORT = "import"
        const val WARN = "warn"
        const val ERROR = "error"

        const val SNAP = "snap"
        const val ID = "id"
        const val BYTES = "bytes"
        const val FILES = "files"
        const val REASON = "reason"
        const val PRE = "pre"

        /** `<src> <key> -> <dst> <dc> files=...`; a PC game's key can have spaces. */
        val MOVE_LINE = Regex("""^(\S+) .+? -> (\S+) .*$""")

        /** `<emu> <snapshot> -> <target> <new id> ...` */
        val IMPORT_LINE = Regex("""^(\S+) \S+ -> (\S+)(?: .*)?$""")
        /** `<id> <key> <src> -> <dst> pre=... files=...` */
        val SYNC_LINE = Regex("""^\S+ \S+ (\S+) -> (\S+)(?: .*)?$""")

        /** `sync <id> <dst> open`, after `skip`. */
        val SYNC_WAITING_LINE = Regex("""^sync \S+ (\S+) open$""")

        /** `sync <id> <key> conflict`, after `warn`. */
        val SYNC_CONFLICT_LINE = Regex("""^sync (\S+) (\S+) conflict$""")
        val KEY_VALUE = Regex("""(\w+)=(\S*)""")

        fun keyValues(text: String): Map<String, String> =
            KEY_VALUE.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }
}
