package jr.brian.thorsm.ui.performance

import jr.brian.thorsm.data.log.TimelineEvent
import jr.brian.thorsm.data.log.TimelineKind
import jr.brian.thorsm.ui.components.ChartPoint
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

/** Each snapshot's (and app backup's) own size, one point per backup, x in seconds. */
fun snapshotSizeSeries(events: List<TimelineEvent>): List<ChartPoint> =
    events.filter { it.kind in BACKUP_KINDS }.mapNotNull { event -> event.bytes?.let { ChartPoint(event.time.chartX(), it.toFloat()) } }

/** A restore, copy or import: marked on the snapshot size chart. */
fun isRestore(kind: TimelineKind): Boolean = kind in RESTORE_KINDS

private val BACKUP_KINDS = setOf(TimelineKind.BACKUP, TimelineKind.APP_BACKUP)
private val RESTORE_KINDS = setOf(TimelineKind.RESTORE, TimelineKind.APP_RESTORE, TimelineKind.MOVE, TimelineKind.IMPORT)
