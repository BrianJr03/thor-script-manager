package jr.brian.thorsm.data.snapshots

/** What savescript_move.txt is about: a dry run, a copy that went through, or one that stopped part way. */
enum class CopyState(val word: String) {
    PLAN("plan"),
    DONE("done"),
    FAILED("failed");

    companion object {
        fun of(word: String): CopyState? = entries.firstOrNull { it.word == word }
    }
}

/**
 * What copying one PC game's save to another app or container would do, or did: SaveScript's savescript_move.txt
 * (`move request plan`, then `move request`). It lists the target app's containers, every file with whether it's new
 * or overwrites the target's copy, the target's files it leaves alone, warnings, and why it refuses when it does.
 */
data class CopyPlan(
    /** The folder the files go to on the device; null when SaveScript didn't get that far. */
    val targetPath: String?,
    val files: List<CopyFile>,
    val warnings: List<CopyWarning> = emptyList(),
    /** Why SaveScript won't copy (or, [CopyState.FAILED], why it stopped); null when it will. */
    val refusal: CopyRefusal? = null,
    /** Files already in the target that the copy leaves alone (settings, control maps). */
    val kept: List<KeptFile> = emptyList(),
    val state: CopyState = CopyState.PLAN,
    val source: CopySource? = null,
    val target: CopyTarget? = null,
    /** Every container of the target app, whether it has the game, and its Wine user. */
    val containers: List<CopyTargetContainer> = emptyList(),
    /** The top-level folders of the game's save folder on the source side. */
    val sourceFolders: List<CopyFolder> = emptyList(),
    /** The same in the target, where profile folders to copy into are picked from. */
    val targetFolders: List<CopyFolder> = emptyList(),
    /** The profile mapping the run used (`PROFILE`); null without one. */
    val profile: Pair<String, String>? = null,
    /** The pre-move snapshot SaveScript took of the target app first; null when none was taken. */
    val preSnapshot: String? = null,
    /** The files and bytes the copy writes (`END`). */
    val totalFiles: Int = files.size,
    val totalBytes: Long = files.sumOf { it.bytes },
) {
    val bytes: Long get() = totalBytes
    val canCopy: Boolean get() = refusal == null && files.isNotEmpty()

    /** This file answers [request]: same game, snapshot, target app and container. */
    fun isFor(request: CopyRequest): Boolean =
        source == CopySource(request.sourceEmulator, request.snapshot, request.key) &&
            target?.emulator == request.targetEmulator && target.container == request.targetContainer
}

/** `SRC`: the game [key] in snapshot [snapshot] of [emulator]. */
data class CopySource(val emulator: String, val snapshot: String, val key: String)

/** `DST`: the target app, its container (null: only list the containers) and the target folder. */
data class CopyTarget(val emulator: String, val container: String?, val path: String?)

/** `CONTAINER`: one container of the target app. */
data class CopyTargetContainer(val id: String, val hasGame: Boolean, val wineUser: String?)

/** `CHILD`: a top-level folder of one side; [profileLike] when its name is a profile id (8 to 16 hex digits). */
data class CopyFolder(val name: String, val profileLike: Boolean)

enum class CopyFileAction(val word: String) {
    NEW("new"),
    OVERWRITE("overwrite"),

    /** The target already has the same file. */
    SAME("same");

    companion object {
        fun of(word: String): CopyFileAction? = entries.firstOrNull { it.word == word }
    }
}

/** One file the copy writes: its [path] in the target folder, the source's size and time (seconds since 1970). */
data class CopyFile(
    val path: String,
    val action: CopyFileAction,
    val bytes: Long,
    val mtime: Long,
    /**
     * The target's copy was changed after the one in the snapshot, so copying would put an older save over it. Only for
     * an [CopyFileAction.OVERWRITE]: a [CopyFileAction.SAME] file has the same bytes whatever its time says.
     */
    val targetNewer: Boolean = false,
    val targetBytes: Long? = null,
    val targetMtime: Long? = null,
)

/** `KEEP`: a file in the target the copy leaves as it is. */
data class KeptFile(val path: String, val bytes: Long?, val mtime: Long?)

sealed interface CopyWarning {
    /** The target app syncs this game with Steam Cloud, which may put its own copy back. */
    data object SteamCloud : CopyWarning

    /**
     * The save sits in a profile folder ([source], like Goldberg's `0F74F4C4`) that the target doesn't have; it has
     * [targets] instead (`638303EC`). The user picks which one the files go into.
     */
    data class ProfileMismatch(val source: String, val targets: List<String>) : CopyWarning

    /** The target app is running ([names]); the copy closes it first. */
    data class AppRunning(val names: String) : CopyWarning
}

/** `REFUSE`: why SaveScript won't copy, by [code] (`no_container`, `steam_userdata`, ...) and in its own words. */
data class CopyRefusal(val code: String, val message: String) {
    companion object {
        const val NO_CONTAINER = "no_container"
        const val STEAM_USERDATA = "steam_userdata"
        const val LINUX_GAME = "linux_game"
        const val FAILED = "failed"
    }
}

/**
 * What to copy: [key] of [sourceEmulator]'s snapshot [snapshot] into [targetContainer] of [targetEmulator]. A null
 * [targetContainer] asks only for the target app's containers.
 */
data class CopyRequest(
    val sourceEmulator: String,
    val snapshot: String,
    val key: String,
    val targetEmulator: String,
    val targetContainer: String?,
    /** The profile folder mapping `<source child>:<target child>` when the plan warned of a mismatch; null otherwise. */
    val profile: Pair<String, String>? = null,
) {
    /**
     * savescript_move_request.txt for this request, tab separated (`SRC`, `DST`, `PROFILE`). Null when a value is
     * empty or holds a tab or a line break, which the file can't carry.
     */
    fun requestText(): String? {
        val values = listOfNotNull(sourceEmulator, snapshot, key, targetEmulator, targetContainer, profile?.first, profile?.second)
        if (values.any { v -> v.isEmpty() || v.any { it == TAB || it == '\n' || it == '\r' } }) return null
        return buildString {
            append(listOf("SRC", sourceEmulator, snapshot, key).joinToString(TAB.toString())).append('\n')
            append(listOf("DST", targetEmulator, targetContainer ?: NONE).joinToString(TAB.toString())).append('\n')
            profile?.let { (a, b) -> append(listOf("PROFILE", a, b).joinToString(TAB.toString())).append('\n') }
        }
    }

    private companion object {
        const val TAB = '\t'
        const val NONE = "-"
    }
}

/**
 * Reads savescript_move.txt (see savescript_move.sh in save-script): tab separated records, the first `MOVE <time>
 * <version> <plan|done|failed>`, then SRC, DST, CONTAINER, CHILD, PROFILE, FILE, KEEP, WARN, PRE, REFUSE and END.
 * Unknown records and lines that don't fit are skipped, so later versions can add some. Null without a MOVE line.
 */
object CopyPlanParser {
    private const val NONE = "-"
    private const val LIST_SEPARATOR = '|'

    fun parse(text: String): CopyPlan? {
        val lines = text.split('\n').map { it.removeSuffix("\r") }.filter { it.isNotEmpty() }.map { it.split('\t') }
        val head = lines.firstOrNull()?.takeIf { it.size >= 4 && it[0] == "MOVE" } ?: return null
        val state = CopyState.of(head[3]) ?: return null
        val read = Records()
        lines.drop(1).forEach(read::add)
        return CopyPlan(
            targetPath = read.target?.path,
            files = read.files,
            warnings = read.warnings,
            refusal = read.refusal,
            kept = read.kept,
            state = state,
            source = read.source,
            target = read.target,
            containers = read.containers,
            sourceFolders = read.sourceFolders,
            targetFolders = read.targetFolders,
            profile = read.profile,
            preSnapshot = read.pre,
            totalFiles = read.end?.first ?: read.files.size,
            totalBytes = read.end?.second ?: read.files.sumOf { it.bytes },
        )
    }

    /** The records after MOVE, as they're read. */
    private class Records {
        var source: CopySource? = null
        var target: CopyTarget? = null
        val containers = mutableListOf<CopyTargetContainer>()
        val sourceFolders = mutableListOf<CopyFolder>()
        val targetFolders = mutableListOf<CopyFolder>()
        var profile: Pair<String, String>? = null
        val files = mutableListOf<CopyFile>()
        val kept = mutableListOf<KeptFile>()
        val warnings = mutableListOf<CopyWarning>()
        var pre: String? = null
        var refusal: CopyRefusal? = null
        var end: Pair<Int, Long>? = null

        fun add(r: List<String>) {
            when (r[0]) {
                "SRC" -> if (r.size >= 4) source = CopySource(r[1], r[2], r[3])
                "DST" -> if (r.size >= 4) target = CopyTarget(r[1], r[2].orNone(), r[3].orNone())
                "CONTAINER" -> if (r.size >= 4) containers += CopyTargetContainer(r[1], r[2] == "1", r[3].orNone())
                "CHILD" -> if (r.size >= 4) child(r)
                "PROFILE" -> if (r.size >= 3) profile = r[1] to r[2]
                "FILE" -> file(r)?.let { files += it }
                "KEEP" -> if (r.size >= 2) kept += KeptFile(r[1], r.getOrNull(2)?.toLongOrNull(), r.getOrNull(3)?.toLongOrNull())
                "WARN" -> warning(r)?.let { warnings += it }
                "PRE" -> if (r.size >= 2) pre = r[1].takeIf { it != "none" && it != NONE }
                "REFUSE" -> if (r.size >= 2) refusal = CopyRefusal(r[1], r.drop(2).joinToString("\t"))
                "END" -> if (r.size >= 3) end = (r[1].toIntOrNull() ?: 0) to (r[2].toLongOrNull() ?: 0L)
            }
        }

        private fun child(r: List<String>) {
            val folder = CopyFolder(r[2], r[3] == "1")
            when (r[1]) {
                "src" -> sourceFolders += folder
                "dst" -> targetFolders += folder
            }
        }

        private fun file(r: List<String>): CopyFile? {
            if (r.size < 8) return null
            val action = CopyFileAction.of(r[1]) ?: return null
            return CopyFile(
                path = r[2],
                action = action,
                bytes = r[3].toLongOrNull() ?: 0,
                mtime = r[4].toLongOrNull() ?: 0,
                // A same file has the same bytes; a newer time on the target's copy doesn't matter then.
                targetNewer = action == CopyFileAction.OVERWRITE && r[7] == "dst",
                targetBytes = r[5].toLongOrNull(),
                targetMtime = r[6].toLongOrNull(),
            )
        }

        /** A WARN line. A profile mismatch offers the target's profile-like folders, else the names on the line. */
        private fun warning(r: List<String>): CopyWarning? = when (r.getOrNull(1)) {
            "steam_cloud" -> CopyWarning.SteamCloud
            "profile_mismatch" -> {
                val sources = r.getOrNull(2).orEmpty().split(LIST_SEPARATOR).filter { it.isNotEmpty() }
                val named = r.getOrNull(3).orEmpty().split(LIST_SEPARATOR).filter { it.isNotEmpty() }
                val targets = targetFolders.filter { it.profileLike }.map { it.name }.ifEmpty { named }
                sources.firstOrNull()?.let { CopyWarning.ProfileMismatch(it, targets) }
            }
            "app_running" -> CopyWarning.AppRunning(r.getOrNull(2).orEmpty())
            else -> null
        }

        private fun String.orNone(): String? = takeIf { it != NONE && it.isNotEmpty() }
    }
}
