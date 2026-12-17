package jr.brian.thorsm.data.sync

import jr.brian.thorsm.data.snapshots.SnapshotIds

/** What wrote savescript_sync.txt: the `SYNC` line's last word. */
enum class SyncRun(val word: String) {
    PLAN("plan"),
    DONE("done"),
    FAILED("failed"),
    STATUS("status");

    companion object {
        fun of(word: String): SyncRun? = entries.firstOrNull { it.word == word }
    }
}

/** A sync group's state, as SaveScript's ledger has it (`invalid`: the conf line was refused). */
enum class SyncState(val word: String) {
    OK("ok"),
    PENDING("pending"),
    CONFLICT("conflict"),
    ERROR("error"),
    INVALID("invalid");

    companion object {
        fun of(word: String): SyncState? = entries.firstOrNull { it.word == word }
    }
}

/**
 * One app of a sync group. [liveMtime] (seconds since 1970) and [liveBytes] are its save as it is now, null when it has
 * none; [changedSinceSync] is true when it has progress the last sync didn't carry.
 */
data class SyncMember(
    val emulator: String,
    val key: String,
    val installed: Boolean,
    val liveMtime: Long?,
    val liveBytes: Long?,
    val changedSinceSync: Boolean,
)

/** The group's last sync: [source]'s save copied into [target], after the [preSnapshot] safety snapshot of [target]. */
data class SyncLast(val time: Long?, val source: String?, val target: String?, val preSnapshot: String?) {
    /** The target and its -presync snapshot, which Undo last sync restores; null when either is unknown. */
    val undo: Pair<String, String>?
        get() = if (target != null && preSnapshot != null) target to preSnapshot else null
}

data class SyncGroupStatus(
    val id: String,
    val state: SyncState,
    val reason: String?,
    val members: List<SyncMember>,
    val last: SyncLast?,
)

/** savescript_sync.txt: when and by which SaveScript it was written, why, and every sync group. */
data class SyncResult(val time: Long, val version: String, val run: SyncRun, val groups: List<SyncGroupStatus>)

/**
 * Reads savescript_sync.txt (tab separated: `SYNC`, then `GROUP`, `MEMBER` and `LAST` lines per group). Null when the
 * first line isn't a `SYNC` line. Lines it doesn't know, or with too few fields, are left out; a state it doesn't
 * know reads as [SyncState.ERROR] so the group still shows.
 */
object SyncResultParser {
    private const val TAB = '\t'
    private const val NONE = "-"

    fun parse(text: String): SyncResult? {
        val lines = text.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.map { it.split(TAB) }.toList()
        val head = lines.firstOrNull()?.takeIf { it.size >= 4 && it[0] == "SYNC" } ?: return null
        val run = SyncRun.of(head[3]) ?: return null
        val order = mutableListOf<String>()
        val groups = mutableMapOf<String, Pair<SyncState, String?>>()
        val members = mutableMapOf<String, MutableList<SyncMember>>()
        val lasts = mutableMapOf<String, SyncLast>()
        lines.drop(1).forEach { f ->
            when (f[0]) {
                "GROUP" -> if (f.size >= 4) {
                    if (f[1] !in groups) order += f[1]
                    groups[f[1]] = (SyncState.of(f[2]) ?: SyncState.ERROR) to f[3].orNull()
                }
                "MEMBER" -> if (f.size >= 8) {
                    members.getOrPut(f[1]) { mutableListOf() } +=
                        SyncMember(f[2], f[3], f[4] == "1", f[5].toLongOrNull(), f[6].toLongOrNull(), f[7] == "1")
                }
                "LAST" -> if (f.size >= 6) {
                    val last = SyncLast(f[2].toLongOrNull(), f[3].orNull(), f[4].orNull(), f[5].orNull())
                    // `LAST <id> - - - -`: never synced.
                    if (last.time != null || last.source != null) lasts[f[1]] = last
                }
            }
        }
        return SyncResult(
            time = head[1].toLongOrNull() ?: 0,
            version = head[2],
            run = run,
            groups = order.map { id ->
                val (state, reason) = groups.getValue(id)
                SyncGroupStatus(id, state, reason, members[id].orEmpty(), lasts[id])
            },
        )
    }

    private fun String.orNull(): String? = takeUnless { it == NONE || it.isEmpty() }
}

/**
 * A `sync request`: copy [source]'s latest snapshot into the other app of group [group] (the conflict's winner), or,
 * with [undo] ([SyncRequest.undo]), put back the save the last sync's target had before it (A7: SaveScript restores
 * only that game, from LAST's -presync snapshot). [force] skips SaveScript's shrink hold (A17); ThorSM sets it only
 * after the user confirmed that a smaller-looking save should replace the other app's.
 */
data class SyncRequest(val group: String, val source: String?, val undo: Boolean = false, val force: Boolean = false) {
    /**
     * savescript_sync_request.txt: `GROUP`, then `SRC` (and `FORCE 1` with [force]) or `UNDO 1`. Null when the group or
     * app id isn't one SaveScript takes.
     */
    fun requestText(): String? {
        if (!SyncGroupIds.isValid(group)) return null
        if (undo) return "GROUP\t$group\nUNDO\t1\n"
        if (source == null || !SnapshotIds.isValid(source)) return null
        val text = "GROUP\t$group\nSRC\t$source\n"
        return if (force) "${text}FORCE\t1\n" else text
    }

    companion object {
        /** Undo group [group]'s last sync. */
        fun undo(group: String): SyncRequest = SyncRequest(group, source = null, undo = true)
    }
}

/** Sync group ids: `SYNC_<id>` in the conf. */
object SyncGroupIds {
    private val ID = Regex("^[a-z0-9]{1,16}$")

    fun isValid(id: String): Boolean = ID.matches(id)
}
