package jr.brian.thorsm.data.snapshots

import androidx.annotation.StringRes
import jr.brian.thorsm.R

/** Which way savescript_transfer.txt went: a snapshot out to a file, or a file in as a snapshot. */
enum class TransferKind(val word: String) {
    EXPORT("export"),
    IMPORT("import");

    companion object {
        fun of(word: String): TransferKind? = entries.firstOrNull { it.word == word }
    }
}

/** What savescript_transfer.txt is about: a dry run, a run that went through, or one that didn't. */
enum class TransferState(val word: String) {
    PLAN("plan"),
    DONE("done"),
    FAILED("failed");

    companion object {
        fun of(word: String): TransferState? = entries.firstOrNull { it.word == word }
    }
}

/** `FILE`: the export SaveScript wrote, as the root shell names it, and its size. */
data class ExportedFile(val path: String, val bytes: Long)

/** `SRC`: the snapshot in an export file, as the other device took it. */
data class ImportSource(
    val emulator: String,
    val packageName: String,
    val snapshot: String,
    /** Seconds since 1970, 0 when the file didn't say. */
    val time: Long,
    /** The SaveScript version that exported it; null when the file didn't say. */
    val savescriptVersion: String?,
)

/** Whether a file's snapshot can go to an app on this device. */
enum class ImportTargetState(val word: String) {
    /** The same app: it goes there as it is. */
    OK("ok"),

    /** A related app (Eden to Eden Nightly): it goes there when the request names it (`AS`). */
    NEEDS_AS("needs-as"),
    REFUSED("refused");

    companion object {
        fun of(word: String): ImportTargetState? = entries.firstOrNull { it.word == word }
    }
}

/** `TARGET`: an app on this device and whether the snapshot can go to it. */
data class ImportTarget(val emulator: String, val state: ImportTargetState)

/** `PROFILE`: one Eden-family profile on the target, by user id, with its name when it has one. */
data class ImportProfile(val id: String, val name: String?)

/** `GAME`: one game the snapshot holds, by key, with its name when the file has one. */
data class ImportGame(val key: String, val name: String?)

/** `NEW`: the snapshot an import added to this device's backups. */
data class ImportedSnapshot(val emulator: String, val id: String)

/** SaveScript's stable error codes (savescript_transfer.sh's header), each with what ThorSM says for it. */
enum class TransferErrorCode(val word: String, @StringRes val messageRes: Int) {
    BAD_ARGS("bad-args", R.string.snapshots_transfer_error_bad_args),
    BUSY("busy", R.string.snapshots_transfer_error_busy),
    NOT_FOUND("not-found", R.string.snapshots_transfer_error_not_found),
    BAD_SNAPSHOT("bad-snapshot", R.string.snapshots_transfer_error_bad_snapshot),
    NO_TAR("no-tar", R.string.snapshots_transfer_error_no_tar),
    NO_SPACE("no-space", R.string.snapshots_transfer_error_no_space),
    WRITE_FAILED("write-failed", R.string.snapshots_transfer_error_write_failed),
    BAD_FILE("bad-file", R.string.snapshots_transfer_error_bad_file),
    BAD_HEADER("bad-header", R.string.snapshots_transfer_error_bad_header),
    NEWER_FORMAT("newer-format", R.string.snapshots_transfer_error_newer_format),
    DAMAGED("damaged", R.string.snapshots_transfer_error_damaged),
    NO_TARGET("no-target", R.string.snapshots_transfer_error_no_target),

    /** The exporter's app isn't set up here, a related one is: the review asks which (`AS`). */
    NEEDS_AS("needs-as", R.string.snapshots_transfer_error_needs_as),
    APP_MISMATCH("app-mismatch", R.string.snapshots_transfer_error_app_mismatch),
    PATHS_DIFFER("paths-differ", R.string.snapshots_transfer_error_paths_differ),

    /** The Eden-family target has several profiles: the review asks which (`PROFILE`). */
    NEEDS_PROFILE("needs-profile", R.string.snapshots_transfer_error_needs_profile),
    NO_PROFILE("no-profile", R.string.snapshots_transfer_error_no_profile),
    BAD_PROFILE("bad-profile", R.string.snapshots_transfer_error_bad_profile),
    PROFILE_CLASH("profile-clash", R.string.snapshots_transfer_error_profile_clash),
    EXISTS("exists", R.string.snapshots_transfer_error_exists);

    companion object {
        fun of(word: String): TransferErrorCode? = entries.firstOrNull { it.word == word }
    }
}

/** `ERROR`: why SaveScript didn't export or import, by [code] and in its own words. [known] is null for a newer code. */
data class TransferError(val code: String, val message: String) {
    val known: TransferErrorCode? get() = TransferErrorCode.of(code)
}

/**
 * SaveScript's answer in savescript_transfer.txt: an export's file, or what an import would do or did (the snapshot,
 * the apps it can go to, the target's profiles, its games and the snapshot it added), or why it didn't.
 */
data class TransferResult(
    /** Seconds since 1970 when SaveScript wrote it. */
    val time: Long,
    val version: String,
    val kind: TransferKind,
    val state: TransferState,
    val file: ExportedFile? = null,
    val source: ImportSource? = null,
    val targets: List<ImportTarget> = emptyList(),
    val profiles: List<ImportProfile> = emptyList(),
    val games: List<ImportGame> = emptyList(),
    val imported: ImportedSnapshot? = null,
    val error: TransferError? = null,
) {
    /** It went through: done, with nothing wrong. */
    val succeeded: Boolean get() = state == TransferState.DONE && error == null

    /** The apps the snapshot can go to: the same app first, then related ones. */
    val candidates: List<ImportTarget>
        get() = targets.filter { it.state != ImportTargetState.REFUSED }.sortedBy { it.state != ImportTargetState.OK }

    /**
     * This file answers a [kind] request started at [since] (seconds since 1970): the same kind, no older than the
     * request ([CLOCK_SLACK_S] for a clock tick), and a dry run for a [plan] or a run for one that isn't. A failure
     * answers either.
     */
    fun answers(kind: TransferKind, plan: Boolean, since: Long): Boolean =
        this.kind == kind && time >= since - CLOCK_SLACK_S &&
            (state == TransferState.FAILED || (state == TransferState.PLAN) == plan)

    /** An export's answer for [request]: the file it names is that snapshot's. */
    fun isExportOf(request: ExportRequest): Boolean = file == null || file.path.endsWith(request.fileName)

    /** An import's answer for [request]: the `FILE` it echoes is the request's (a version without the line is trusted). */
    fun isImportOf(request: ImportRequest): Boolean = file == null || file.path == request.file

    companion object {
        /** The seconds a request's start and SaveScript's `date +%s` may differ by. */
        const val CLOCK_SLACK_S = 5L
    }
}

/** What to export: [snapshot] of [emulator]. */
data class ExportRequest(val emulator: String, val snapshot: String) {
    /** The file's name in Download/SaveScript-export: `<emu>_<snapshot id>.savescript.tar`. */
    val fileName: String get() = "${emulator}_$snapshot$EXPORT_SUFFIX"

    /** savescript_export_request.txt (`SRC <emu> <id>`); null when either isn't a valid id. */
    fun requestText(): String? {
        if (!SnapshotIds.isValid(emulator) || !SnapshotIds.isValid(snapshot)) return null
        return listOf("SRC", emulator, snapshot).joinToString(TAB) + NEWLINE
    }
}

/**
 * What to import: the export [file] (as the root shell names it, under shared storage), to [target] when it's a related
 * app rather than the one it came from, and into Eden profile [profile] when the target has several.
 */
data class ImportRequest(val file: String, val target: String? = null, val profile: String? = null) {
    /**
     * savescript_import_request.txt (`FILE`, then `AS` and `PROFILE` when set). Null when the path isn't an absolute
     * `.savescript.tar` path or a value holds a tab or a line break, or an id isn't valid.
     */
    fun requestText(): String? {
        if (!file.startsWith('/') || !file.endsWith(EXPORT_SUFFIX) || file.any { it == '\t' || it == '\n' || it == '\r' }) return null
        if (file.split('/').any { it == ".." }) return null
        if (listOfNotNull(target, profile).any { !SnapshotIds.isValid(it) }) return null
        return buildString {
            append(listOf("FILE", file).joinToString(TAB)).append(NEWLINE)
            target?.let { append(listOf("AS", it).joinToString(TAB)).append(NEWLINE) }
            profile?.let { append(listOf("PROFILE", it).joinToString(TAB)).append(NEWLINE) }
        }
    }
}

/** The suffix of an export file. */
const val EXPORT_SUFFIX = ".savescript.tar"

/** The suffix SaveScript puts on an imported snapshot's id, maybe followed by a number to keep it unique. */
private val IMPORTED_ID = Regex("""-imported\d*$""")

/** [id] is an imported snapshot's: `<orig id>-imported`, or a unique variant `-imported2`, `-imported3`... */
fun isImportedId(id: String): Boolean = IMPORTED_ID.containsMatchIn(id)

private const val TAB = "\t"
private const val NEWLINE = "\n"

/**
 * Reads savescript_transfer.txt (see savescript_transfer.sh in save-script): tab separated records, the first
 * `TRANSFER <time> <version> <export|import> <plan|done|failed>`, then FILE, SRC, TARGET, PROFILE, GAME, NEW and ERROR.
 * CRs are dropped; unknown records and lines that don't fit are skipped, so later versions can add some. Null without
 * a TRANSFER line.
 */
object TransferResultParser {
    private const val NONE = "-"

    fun parse(text: String): TransferResult? {
        val lines = text.split('\n').map { it.removeSuffix("\r") }.filter { it.isNotEmpty() }.map { it.split('\t') }
        val head = lines.firstOrNull()?.takeIf { it.size >= 5 && it[0] == "TRANSFER" } ?: return null
        val kind = TransferKind.of(head[3]) ?: return null
        val state = TransferState.of(head[4]) ?: return null
        var result = TransferResult(time = head[1].toLongOrNull() ?: 0L, version = head[2], kind = kind, state = state)
        val targets = mutableListOf<ImportTarget>()
        val profiles = mutableListOf<ImportProfile>()
        val games = mutableListOf<ImportGame>()
        lines.drop(1).forEach { r ->
            when (r[0]) {
                "FILE" -> if (r.size >= 2) result = result.copy(file = ExportedFile(r[1], r.getOrNull(2)?.toLongOrNull() ?: 0L))
                "SRC" -> if (r.size >= 4) {
                    result = result.copy(
                        source = ImportSource(r[1], r[2], r[3], r.getOrNull(4)?.toLongOrNull() ?: 0L, r.getOrNull(5)?.orNone()),
                    )
                }
                "TARGET" -> if (r.size >= 3) ImportTargetState.of(r[2])?.let { targets += ImportTarget(r[1], it) }
                "PROFILE" -> if (r.size >= 2) profiles += ImportProfile(r[1], r.getOrNull(2)?.orNone())
                "GAME" -> if (r.size >= 2) games += ImportGame(r[1], r.getOrNull(2)?.orNone())
                "NEW" -> if (r.size >= 3) result = result.copy(imported = ImportedSnapshot(r[1], r[2]))
                "ERROR" -> if (r.size >= 2) result = result.copy(error = TransferError(r[1], r.drop(2).joinToString(TAB)))
            }
        }
        return result.copy(targets = targets, profiles = profiles, games = games)
    }

    private fun String.orNone(): String? = takeIf { it != NONE && it.isNotEmpty() }
}
