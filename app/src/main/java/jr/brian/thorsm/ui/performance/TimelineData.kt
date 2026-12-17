package jr.brian.thorsm.ui.performance

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.log.TimelineEvent
import jr.brian.thorsm.data.log.TimelineKind
import jr.brian.thorsm.ui.components.ChartPoint
import jr.brian.thorsm.ui.tools.WatchedEmulator
import java.time.LocalDate

/** One card of the timeline: up to [TIMELINE_CARD_ROWS] events of one day, newest first. */
data class TimelineCard(val day: LocalDate, val events: List<TimelineEvent>)

/** The newest events shown, out of [total]; older ones are left out so the screen stays short. */
data class TimelinePage(val cards: List<TimelineCard>, val shown: Int, val total: Int)

const val TIMELINE_LIMIT = 60
const val TIMELINE_CARD_ROWS = 10

/**
 * [events] (oldest first, as parsed) as cards, newest first: the newest [limit], one day per card, a busy day split so
 * no card is taller than [perCard] rows (the D-pad stops on each card, and one taller than the screen would be skipped).
 */
fun timelinePage(events: List<TimelineEvent>, limit: Int = TIMELINE_LIMIT, perCard: Int = TIMELINE_CARD_ROWS): TimelinePage {
    val newest = events.asReversed().take(limit)
    val cards = newest.groupBy { it.time.toLocalDate() }
        .flatMap { (day, dayEvents) -> dayEvents.chunked(perCard).map { TimelineCard(day, it) } }
    return TimelinePage(cards, newest.size, events.size)
}

/** A snapshot (emulator id + snapshot id) or an app backup (package + backup id) in the snapshot list. */
data class BackupKey(val owner: String, val id: String)

/**
 * Each backup in [events] that is still kept, at its own size, x in seconds. [kept] is the snapshot list's backups;
 * null while there is no list, which charts nothing rather than pruned backups that are long gone.
 */
fun snapshotSizeSeries(events: List<TimelineEvent>, kept: Set<BackupKey>?): List<ChartPoint> {
    if (kept == null) return emptyList()
    return events.filter { it.kind in BACKUP_KINDS && it.id?.let { id -> BackupKey(it.subject, id) in kept } == true }
        .mapNotNull { event -> event.bytes?.let { ChartPoint(event.time.chartX(), it.toFloat()) } }
}

/** A restore, copy, sync or import: marked on the snapshot size chart. */
fun isRestore(kind: TimelineKind): Boolean = kind in RESTORE_KINDS

private val BACKUP_KINDS = setOf(TimelineKind.BACKUP, TimelineKind.APP_BACKUP)
private val RESTORE_KINDS = setOf(TimelineKind.RESTORE, TimelineKind.APP_RESTORE, TimelineKind.MOVE, TimelineKind.SYNC, TimelineKind.IMPORT)

/** The emulator ids and app packages [events] name: each subject, and the target of a copy, sync or import. */
fun timelineIds(events: List<TimelineEvent>): Set<String> = buildSet {
    events.forEach { event ->
        add(event.subject)
        if (event.kind in TARGET_KINDS) add(event.detail)
    }
    remove("")
}

/**
 * What the timeline calls each of [ids]: an installed watched emulator's name (with its id when another has the same
 * name), else an installed app's name from [appNames]. Ids with neither are left out and show as they are.
 */
fun timelineNames(ids: Set<String>, emulators: Map<String, WatchedEmulator>, appNames: Map<String, String>): Map<String, UiText> =
    ids.mapNotNull { id ->
        val emulator = emulators[id]?.takeIf { it.installed }
        val name = when {
            emulator == null -> appNames[id]?.let { UiText.Raw(it) }
            emulator.showId -> UiText.Res(R.string.emulator_name_with_id, listOf(emulator.name, emulator.id))
            else -> UiText.Raw(emulator.name)
        }
        name?.let { id to it }
    }.toMap()

private val TARGET_KINDS = setOf(TimelineKind.MOVE, TimelineKind.SYNC, TimelineKind.IMPORT)
