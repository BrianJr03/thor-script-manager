package jr.brian.thorsm.ui.tools.sync

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.conf.SyncGroupLine
import jr.brian.thorsm.data.conf.SyncLines
import jr.brian.thorsm.data.games.GameKind
import jr.brian.thorsm.data.games.GameUnit
import jr.brian.thorsm.data.sync.SyncGroupStatus
import jr.brian.thorsm.data.sync.SyncMember
import jr.brian.thorsm.data.sync.SyncState
import jr.brian.thorsm.ui.tools.WatchedEmulator

/** How a group's row reads. Only [NEEDS_LOOK] is gold; [FAILED] is the danger color. */
enum class SyncRowStatus { IN_SYNC, SYNCING, WAITING, NEEDS_LOOK, FAILED, PAUSED, NOT_CHECKED }

/** One linked game on the card. */
data class SyncGroupRow(
    val id: String,
    val key: String,
    /** The game's name from the games list, else its key. */
    val name: String,
    val members: List<WatchedEmulator>,
    val status: SyncRowStatus,
    val paused: Boolean,
    val lastTime: Long? = null,
    val lastSource: String? = null,
    val lastTarget: String? = null,
    /** The app and pre-sync snapshot Undo last sync puts back; null when there's nothing to undo. */
    val undo: Pair<String, String>? = null,
    /** Each app's save as `sync status` saw it, for the conflict pane. */
    val saves: List<SyncMember> = emptyList(),
    /** Why the last sync failed, as SaveScript said; null when it didn't fail or said nothing. */
    val reason: String? = null,
    /** The app Sync now copies from: the last sync's source, else the newest save, else the first app. */
    val retrySource: String? = null,
    /** Undo last sync ran since this sync; Undo stays hidden until a newer sync. */
    val undone: Boolean = false,
    /** A reason SaveScript gives that ThorSM words itself ([reason] is then null). */
    val knownReason: SyncReason? = null,
    /** On a [SyncReason.SHRINK] hold, the app whose save looked smaller (the one that would have been copied). */
    val smallerApp: String? = null,
)

/** SaveScript's reasons the card explains in its own words. */
enum class SyncReason(val word: String) {
    /** `conflict undo` (A10): the last sync was undone and SaveScript holds the game until a save is picked. */
    UNDONE("undo"),

    /** `error excluded files` (A15): an EXCLUDE_ or GAMES_ cut inside the game's saves keeps it from syncing. */
    EXCLUDED_FILES("excluded files"),

    /** `conflict shrink` (A17): the save to copy looked partial next to the other app's, so nothing was copied. */
    SHRINK("shrink");

    companion object {
        fun of(word: String?): SyncReason? = entries.firstOrNull { it.word == word }
    }
}

/**
 * A save of [sourceBytes] looks partial next to one of [targetBytes]: under half its size (A17). SaveScript also holds
 * a copy that lacks top-level folders the target has, but neither the games list nor `sync status` says which folders
 * a save has, so ThorSM can only compare sizes. False when either size is unknown or the target has no save.
 */
fun saveLooksSmaller(sourceBytes: Long?, targetBytes: Long?): Boolean =
    sourceBytes != null && targetBytes != null && targetBytes > 0 && sourceBytes * 2 < targetBytes

/** One app's save of a game that both apps have, from the games list. */
data class SyncSide(val emulator: WatchedEmulator, val mtime: Long, val bytes: Long)

/**
 * A game with a save in at least one app of the family, not linked yet. [apps] is the whole family (the link's
 * members), [sides] the apps that have a save of it; an app without one gets the first copy.
 */
data class SyncCandidate(val key: String, val name: String, val apps: List<WatchedEmulator>, val sides: List<SyncSide>) {
    /** The side whose save changed last; null when they changed at the same second. Shown, never picked for the user. */
    val newest: SyncSide? get() {
        val top = sides.maxByOrNull { it.mtime } ?: return null
        return top.takeIf { sides.count { it.mtime == top.mtime } == 1 }
    }

    /** More than one app has a save, so the user picks the source. */
    val needsPick: Boolean get() = sides.size > 1

    /** The only save, which the first sync copies without asking; null when the user has to pick. */
    val onlySide: SyncSide? get() = sides.singleOrNull()

    /** The apps the first sync from [sourceId] copies into. */
    fun targets(sourceId: String): List<WatchedEmulator> = apps.filter { it.id != sourceId }

    /** [sourceId]'s save looks smaller than a save it would replace ([saveLooksSmaller]). */
    fun looksSmaller(sourceId: String): Boolean {
        val source = side(sourceId) ?: return false
        return sides.any { it.emulator.id != sourceId && saveLooksSmaller(source.bytes, it.bytes) }
    }

    /** The apps with no save of this game yet. */
    val withoutSave: List<WatchedEmulator> get() = apps.filter { app -> sides.none { it.emulator.id == app.id } }

    fun side(appId: String): SyncSide? = sides.firstOrNull { it.emulator.id == appId }
}

enum class SyncStep { GAME, REVIEW }

/** Where focus goes on the card: a row's first button, or Link a game. */
sealed interface SyncFocus {
    data class Row(val id: String) : SyncFocus
    data object Link : SyncFocus
}

/**
 * Linking a game: pick it, then pick whose save the first sync copies ([source]; the only save is picked for the user,
 * never the newer of two), confirm the warning when it looks smaller ([shrinkConfirmed]), then Link.
 */
data class SyncEditor(
    val step: SyncStep = SyncStep.GAME,
    val loading: Boolean = true,
    val candidates: List<SyncCandidate> = emptyList(),
    val chosen: String? = null,
    val error: UiText? = null,
    val linking: Boolean = false,
    /** Saves were found, but every one is linked already. */
    val allLinked: Boolean = false,
    /** The app whose save the first sync copies; null until the user picks one of two. */
    val source: String? = null,
    /** The user confirmed copying a save that [looksSmaller]. */
    val shrinkConfirmed: Boolean = false,
) {
    val chosenCandidate: SyncCandidate? get() = candidates.firstOrNull { it.key == chosen }

    /** The picked source looks smaller than the save it replaces, so Link waits for [shrinkConfirmed]. */
    val looksSmaller: Boolean get() = source?.let { chosenCandidate?.looksSmaller(it) } == true

    val canLink: Boolean
        get() = step == SyncStep.REVIEW && chosenCandidate != null && source != null && (!looksSmaller || shrinkConfirmed) && !linking

    val stepNumber: Int get() = step.ordinal + 1

    companion object {
        val STEPS = SyncStep.entries.size
    }
}

/** The Sync groups card and its editor for the version Tools acts on. */
data class SyncUiState(
    /** The profile can sync; without it the card isn't shown. */
    val available: Boolean = false,
    val folder: String? = null,
    /** The version knows save sync; null until read. */
    val supported: Boolean? = null,
    /** `SYNC=0` turns every link off. */
    val masterOn: Boolean = true,
    /** The watcher runs; null when it can't be told. Links only sync while it does. */
    val watcherRunning: Boolean? = null,
    /** The apps that can be linked, named after their installed apps. */
    val apps: List<WatchedEmulator> = emptyList(),
    val groups: List<SyncGroupRow> = emptyList(),
    val editor: SyncEditor? = null,
    /** The group whose Unlink waits for a yes. */
    val confirmUnlink: String? = null,
    /** The group whose Undo last sync waits for a yes. */
    val confirmUndo: String? = null,
    /** The group whose saves differ in both apps, open in the conflict pane. */
    val conflict: String? = null,
    val message: UiText? = null,
    val busy: Boolean = false,
    /** The app whose save the conflict pane is copying now. */
    val picking: String? = null,
    /** The app picked in the conflict pane whose save looks smaller; the copy waits for [SyncIntent.ConfirmShrink]. */
    val shrinkPick: String? = null,
    /** The group just linked, for the one-time "is linked" line. */
    val linked: String? = null,
    /** Where focus goes once a pane over the card closes or a row changes; cleared by [SyncIntent.FocusDone]. */
    val focus: SyncFocus? = null,
) {
    /** Every app of the family is installed, so a game can be linked. */
    val appsInstalled: Boolean get() = apps.isNotEmpty() && apps.all { it.installed }

    val missingApps: List<WatchedEmulator> get() = apps.filterNot { it.installed }

    val canLink: Boolean get() = supported == true && appsInstalled && !busy

    fun group(id: String?): SyncGroupRow? = groups.firstOrNull { it.id == id }
}

/**
 * The games that can be linked: a save (a unit of kind save) in any app of [apps], while every app is installed (the
 * first sync copies into the app without one). Games a group already links are left out. By name.
 */
fun syncCandidates(units: List<GameUnit>, apps: List<WatchedEmulator>, lines: SyncLines?): List<SyncCandidate> {
    if (apps.size < 2 || apps.any { !it.installed }) return emptyList()
    val byApp = apps.associate { app -> app.id to units.filter { it.emulator == app.id && it.kind == GameKind.SAVE }.associateBy { it.key } }
    val keys = apps.flatMap { byApp.getValue(it.id).keys }.distinct()
    return keys
        .filter { key -> lines?.let { l -> apps.any { l.groupOf(it.id, key) != null } } != true }
        .map { key ->
            val sides = apps.mapNotNull { app -> byApp.getValue(app.id)[key]?.let { SyncSide(app, it.mtime, it.bytes) } }
            val name = apps.firstNotNullOfOrNull { byApp.getValue(it.id)[key]?.name } ?: key
            SyncCandidate(key, name, apps, sides)
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}

/**
 * The card's rows for [lines]: each group with its apps, its game's name ([names] by key) and how it reads from
 * [report] ([syncing] is the group ThorSM copies now).
 */
fun syncRows(
    lines: SyncLines,
    apps: List<WatchedEmulator>,
    names: Map<String, String>,
    report: Map<String, SyncGroupStatus>?,
    syncing: String?,
    undone: Set<String> = emptySet(),
    failedRequests: Set<String> = emptySet(),
): List<SyncGroupRow> = lines.groups.map { group ->
    val status = report?.get(group.id)
    val newest = status?.members?.filter { it.liveMtime != null }?.maxByOrNull { it.liveMtime ?: 0 }?.emulator
    SyncGroupRow(
        id = group.id,
        key = group.key,
        name = names[group.key] ?: group.key,
        members = group.members.map { m -> apps.firstOrNull { it.id == m.emulator } ?: WatchedEmulator(m.emulator, "", null) },
        status = rowStatus(group, status, syncing, group.id in failedRequests),
        paused = group.paused,
        lastTime = status?.last?.time,
        lastSource = status?.last?.source,
        lastTarget = status?.last?.target,
        undo = status?.last?.undo,
        saves = status?.members.orEmpty(),
        reason = status?.reason?.takeIf { it.isNotBlank() && it != NEVER_SYNCED && SyncReason.of(it) == null },
        knownReason = SyncReason.of(status?.reason),
        retrySource = status?.last?.source ?: newest ?: group.members.first().emulator,
        undone = status?.last?.preSnapshot?.let { it in undone } == true,
        smallerApp = status?.takeIf { SyncReason.of(it.reason) == SyncReason.SHRINK }?.let { smallerApp(it.members) },
    )
}

/**
 * The app a shrink hold was about: the only one with progress since the last sync (the save SaveScript was going to
 * copy), else the one with the smallest save.
 */
private fun smallerApp(members: List<SyncMember>): String? =
    members.singleOrNull { it.changedSinceSync }?.emulator
        ?: members.filter { it.liveBytes != null }.minByOrNull { it.liveBytes ?: 0 }?.emulator

/** [source]'s save looks smaller than another app's save in [SyncGroupRow.saves], which it would replace. */
fun SyncGroupRow.pickLooksSmaller(source: String): Boolean {
    val bytes = saves.firstOrNull { it.emulator == source }?.liveBytes
    return saves.any { it.emulator != source && saveLooksSmaller(bytes, it.liveBytes) }
}

/** SaveScript's reason for a valid group that has never synced (A8). */
private const val NEVER_SYNCED = "never_synced"

/** `sync <id> <key> undo <dst> pre=<presync id> files=<n>` in SaveScript's log (A7). Group 1 is the presync id. */
private val UNDO_LINE = Regex("""\bsync \S+ \S+ undo \S+ pre=(\S+)""")

/**
 * The -presync snapshots whose sync was undone, from SaveScript's [log]. The ledger keeps LAST after an undo (A4), so a
 * row whose LAST still names one of these has nothing left to undo, even after ThorSM restarts.
 */
fun undoneSnapshots(log: String): Set<String> = UNDO_LINE.findAll(log).map { it.groupValues[1] }.toSet()

private fun rowStatus(group: SyncGroupLine, status: SyncGroupStatus?, syncing: String?, requestFailed: Boolean): SyncRowStatus = when {
    group.paused -> SyncRowStatus.PAUSED
    group.id == syncing -> SyncRowStatus.SYNCING
    // The first sync didn't run (Link's request failed) and nothing newer says otherwise: offer Sync now.
    requestFailed && status?.last?.time == null -> SyncRowStatus.FAILED
    status == null -> SyncRowStatus.NOT_CHECKED
    else -> when (status.state) {
        // A valid group with no sync yet (no LAST time) never got its first copy.
        SyncState.OK -> if (status.last?.time == null) SyncRowStatus.FAILED else SyncRowStatus.IN_SYNC
        SyncState.PENDING -> SyncRowStatus.WAITING
        SyncState.CONFLICT -> SyncRowStatus.NEEDS_LOOK
        SyncState.ERROR, SyncState.INVALID -> SyncRowStatus.FAILED
    }
}
