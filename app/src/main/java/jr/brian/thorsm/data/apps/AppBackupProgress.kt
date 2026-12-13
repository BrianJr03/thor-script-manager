package jr.brian.thorsm.data.apps

import jr.brian.thorsm.data.snapshots.SnapshotIds

/** Where an app backup is, as savescript_progress.txt says: closing the app, each part, then done or failed. */
enum class AppBackupPhase(val word: String) {
    /** Closing the app and measuring what it will read. */
    STOP("stop"),
    APK("apk"),
    DATA("data"),

    /** Android/data and obb. */
    EXT("ext"),
    FINISH("finish"),
    DONE("done"),
    FAILED("failed");

    val finished: Boolean get() = this == DONE || this == FAILED

    companion object {
        fun of(word: String): AppBackupPhase? = entries.firstOrNull { it.word == word }
    }
}

/**
 * savescript_progress.txt: one backup of [packageName] at [phase] (null: a phase this version doesn't know, still
 * running), [done] of [total] bytes read, before compression. [id] is null until the backup has one; [message] says why
 * it failed.
 */
data class AppBackupProgress(
    /** Seconds since 1970, from the device's clock when SaveScript wrote the line. */
    val time: Long,
    val version: String,
    val packageName: String,
    val id: String?,
    val phase: AppBackupPhase?,
    val done: Long,
    val total: Long,
    val message: String? = null,
) {
    val finished: Boolean get() = phase?.finished == true

    /** How far it is, 0 to 1; null while the total isn't known yet. */
    val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

/**
 * Reads savescript_progress.txt (savescript_progress.sh, save-script docs/progress.md), keeping only an app backup's
 * line. One tab separated line: `PROGRESS <time> <version> <pid> <command> <subject> <id or -> <phase> <done> <total>
 * <unit> <part> <exit code or -> [<message>]`. CRs are dropped. Null when the line isn't one, belongs to another command
 * (a snapshot, restore, copy, export or import uses the same file), or a number or the package isn't valid.
 */
object AppProgressParser {
    private const val PROGRESS = "PROGRESS"
    private const val APPBACKUP = "appbackup"
    private const val FIELDS = 13
    private val WHOLE_NUMBER = Regex("""\d{1,18}""")

    fun parse(text: String): AppBackupProgress? {
        val f = text.split('\n').map { it.removeSuffix("\r") }.firstOrNull { it.isNotBlank() }?.split('\t') ?: return null
        if (f.size < FIELDS || f[0] != PROGRESS || f[4] != APPBACKUP) return null
        if (!AppNames.isValidPackage(f[5])) return null
        if (listOf(f[1], f[8], f[9]).any { !WHOLE_NUMBER.matches(it) }) return null
        return AppBackupProgress(
            time = f[1].toLong(),
            version = f[2],
            packageName = f[5],
            id = f[6].takeIf { it != AppNames.NONE && SnapshotIds.isValid(it) },
            phase = AppBackupPhase.of(f[7]),
            done = f[8].toLong(),
            total = f[9].toLong(),
            message = f.drop(FIELDS).joinToString("\t").takeIf { it.isNotBlank() },
        )
    }
}

/** What to back up: [packageName], leaving out the game installs in its data unless [keepGameFiles]. */
data class AppBackupRequest(val packageName: String, val keepGameFiles: Boolean = false) {
    /** savescript_app_request.txt (`APP`, `GAMEFILES`); null when the package isn't valid. */
    fun requestText(): String? {
        if (!AppNames.isValidPackage(packageName)) return null
        val games = if (keepGameFiles) GAMEFILES_KEEP else GAMEFILES_SKIP
        return "APP$TAB$packageName$NEWLINE" + "GAMEFILES$TAB$games$NEWLINE"
    }

    private companion object {
        const val TAB = "\t"
        const val NEWLINE = "\n"
        const val GAMEFILES_KEEP = "keep"
        const val GAMEFILES_SKIP = "skip"
    }
}

/**
 * One app backup from the snapshots list (`list` with no emulator): `APP <package> <id> <time> <bytes> <versionName>
 * <flags>`. [time] is seconds since 1970 (0 when unknown), [bytes] its size on disk.
 */
data class AppBackup(
    val packageName: String,
    val id: String,
    val time: Long,
    val bytes: Long,
    val versionName: String?,
    val flags: Set<AppFlag> = emptySet(),
)

/** About how long a backup has left, from two progress readings of the same run. */
object AppBackupEta {
    /** Readings closer together than this say too little about the speed. */
    const val MIN_SECONDS = 5L

    /**
     * Seconds left at the speed from [first] to [last]; null until they are [MIN_SECONDS] apart, while nothing was
     * read in between, or without a total.
     */
    fun secondsLeft(first: AppBackupProgress, last: AppBackupProgress): Long? {
        val seconds = last.time - first.time
        val read = last.done - first.done
        if (seconds < MIN_SECONDS || read <= 0 || last.total <= 0) return null
        val left = (last.total - last.done).coerceAtLeast(0L)
        return (left.toDouble() * seconds / read).toLong()
    }
}
