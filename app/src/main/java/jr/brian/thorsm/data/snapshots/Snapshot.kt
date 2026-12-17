package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.core.ShellSafe

/** Why SaveScript took a snapshot: the `reason=` word in its header. */
enum class SnapshotReason(val word: String) {
    /** Back up, or `now` by hand. */
    MANUAL("manual"),

    /** Shortly after the emulator closed. */
    CLOSE("close"),

    /** Every so often while the emulator stayed open. */
    INTERVAL("interval"),

    /** The safety snapshot a restore takes of the files it is about to replace. */
    PRERESTORE("prerestore"),

    /** The safety snapshot a copy (move) of another app's save takes of the target app first. */
    PREMOVE("premove"),

    /** The safety snapshot a save sync takes of the target app before copying the other app's save in. */
    PRESYNC("presync"),

    /** Brought in from another device's export; the original reason stays with the other device. */
    IMPORTED("imported");

    companion object {
        fun of(word: String): SnapshotReason? = entries.firstOrNull { it.word == word }
    }
}

/** Which games a snapshot holds, from its header's `games=` line. */
sealed interface SnapshotGames {
    /** Everything the emulator had (`*`): a pre-restore snapshot. */
    data object Everything : SnapshotGames

    /** The chosen games' keys, as the games list names them. */
    data class Chosen(val keys: List<String>) : SnapshotGames
}

/**
 * One snapshot: its line in savescript_list.txt, plus the [reason] and [games] from its header when the header could
 * be read and belongs to it. [time] is in seconds since 1970, 0 when SaveScript didn't know.
 */
data class Snapshot(
    val emulator: String,
    val id: String,
    val time: Long,
    val bytes: Long,
    val files: Long,
    /** The emulator's version when it was taken; null when SaveScript didn't know it. */
    val emulatorVersion: String?,
    /** It holds save states as well as saves. */
    val states: Boolean,
    val reason: SnapshotReason? = null,
    val games: SnapshotGames? = null,
) {
    /** The safety snapshot of a restore: by its header, or by its id when the header couldn't be read. */
    val preRestore: Boolean
        get() = reason == SnapshotReason.PRERESTORE || (reason == null && id.endsWith(PRERESTORE_SUFFIX))

    /** The safety snapshot of a copy into this app: by its header, or by its id when the header couldn't be read. */
    val preMove: Boolean
        get() = reason == SnapshotReason.PREMOVE || (reason == null && id.endsWith(PREMOVE_SUFFIX))

    /** The safety snapshot of a save sync into this app: by its header, or by its id when the header couldn't be read. */
    val preSync: Boolean
        get() = reason == SnapshotReason.PRESYNC || (reason == null && id.endsWith(PRESYNC_SUFFIX))

    /** Brought in from another device's export: by its header, or by its id (`-imported`, `-imported2`...) without one. */
    val imported: Boolean get() = reason == SnapshotReason.IMPORTED || (reason == null && isImportedId(id))

    companion object {
        /** SaveScript ends a pre-restore snapshot's id with this. */
        const val PRERESTORE_SUFFIX = "-prerestore"

        /** SaveScript ends a pre-move snapshot's id with this. */
        const val PREMOVE_SUFFIX = "-premove"

        /** SaveScript ends a pre-sync snapshot's id with this. */
        const val PRESYNC_SUFFIX = "-presync"
    }
}

/** Snapshot and emulator ids. */
object SnapshotIds {
    /**
     * SaveScript's `valid_id` (letters, digits, `.`, `_` and `-`, not `.` or `..`), and not starting with `-`, so it
     * can't be taken as an option: the ids ThorSM reads from the list, builds paths from and passes to `restore`.
     */
    fun isValid(id: String): Boolean = ShellSafe.isSafeName(id)
}

/**
 * [snapshot] with the reason and games of [meta], its header. A header that names another snapshot or emulator
 * (copied or renamed by hand) is left out, as is a header that couldn't be read (null).
 */
fun withMeta(snapshot: Snapshot, meta: SnapshotMeta?): Snapshot {
    if (meta == null || !meta.belongsTo(snapshot)) return snapshot
    return snapshot.copy(reason = meta.reason, games = meta.games)
}

/** Each emulator's snapshots, newest first (by time, then id), the emulators in the order they first appear. */
fun byEmulator(snapshots: List<Snapshot>): Map<String, List<Snapshot>> =
    snapshots.groupBy { it.emulator }.mapValues { (_, list) -> list.sortedWith(NEWEST_FIRST) }

private val NEWEST_FIRST: Comparator<Snapshot> = compareByDescending<Snapshot> { it.time }.thenByDescending { it.id }
