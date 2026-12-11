package jr.brian.thorsm.data.snapshots

/**
 * What copying one PC game's save to another app or container would do: SaveScript's dry run (`move ... plan`). It
 * lists every file with whether it's [CopyFileAction.NEW] or [CopyFileAction.OVERWRITE]s the target's copy, warns about
 * things that may undo or misplace the copy, and says why it refuses when it does.
 */
data class CopyPlan(
    /** The folder the files go to on the device. */
    val targetPath: String,
    val files: List<CopyFile>,
    val warnings: List<CopyWarning> = emptyList(),
    /** Why SaveScript won't copy; null when it will. */
    val refusal: CopyRefusal? = null,
    /** Files already in the target that the copy leaves alone (settings, control maps). */
    val kept: List<String> = emptyList(),
) {
    val bytes: Long get() = files.sumOf { it.bytes }
    val canCopy: Boolean get() = refusal == null && files.isNotEmpty()
}

enum class CopyFileAction { NEW, OVERWRITE }

/** One file the copy writes: its [path] under the game's save folder, size and time (seconds since 1970). */
data class CopyFile(
    val path: String,
    val action: CopyFileAction,
    val bytes: Long,
    val mtime: Long,
    /** The target's copy was changed after the one in the snapshot: copying would put an older save over it. */
    val targetNewer: Boolean = false,
)

sealed interface CopyWarning {
    /** The target app syncs this game with Steam Cloud, which may put its own copy back. */
    data object SteamCloud : CopyWarning

    /**
     * The save sits in a profile folder ([source], like Goldberg's `0F74F4C4`) that the target doesn't have; it has
     * [targets] instead (`638303EC`). The user picks which one the files go into.
     */
    data class ProfileMismatch(val source: String, val targets: List<String>) : CopyWarning
}

sealed interface CopyRefusal {
    /** The target container is gone (or never existed). */
    data object TargetMissing : CopyRefusal

    /** The save is in Steam's own userdata folder, which SaveScript doesn't copy. */
    data object Userdata : CopyRefusal

    /** Any other reason, in SaveScript's words. */
    data class Other(val reason: String) : CopyRefusal
}

/** What to copy: [key] of [sourceEmulator]'s snapshot [snapshot] into [targetContainer] of [targetEmulator]. */
data class CopyRequest(
    val sourceEmulator: String,
    val snapshot: String,
    val key: String,
    val targetEmulator: String,
    val targetContainer: String,
    /** The profile folder mapping `<source child>:<target child>` when the plan warned of a mismatch; null otherwise. */
    val profile: Pair<String, String>? = null,
)

/**
 * Reads the plan file SaveScript's dry run writes. The format is still being settled in save-script #73, so this reads
 * nothing yet and every plan comes back null (the copy flow then says the script can't copy yet).
 */
object CopyPlanParser {
    @Suppress("UNUSED_PARAMETER")
    fun parse(text: String): CopyPlan? = null
}
