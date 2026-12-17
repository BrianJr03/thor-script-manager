package jr.brian.thorsm.ui.performance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.log.BackupReason
import jr.brian.thorsm.data.log.SaveScriptLogParser
import jr.brian.thorsm.data.log.TimelineEvent
import jr.brian.thorsm.data.log.TimelineKind
import jr.brian.thorsm.ui.components.ChartMarker
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.TimeSeriesChart
import jr.brian.thorsm.ui.formatDay
import jr.brian.thorsm.ui.formatTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.formatBytes
import java.time.LocalDateTime

/**
 * An event log (SaveScript's) as a chart of each snapshot's size and a timeline of its newest events, one card per day.
 * [events] are oldest first, as parsed. [kept] is the snapshot list's backups: only those are charted (null: no list).
 * [names] is what to call each emulator id or app package; one without a name shows as it is.
 */
@Composable
fun EventTimeline(events: List<TimelineEvent>, kept: Set<BackupKey>?, names: Map<String, UiText>, modifier: Modifier = Modifier) {
    val page = remember(events) { timelinePage(events) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.lg)) {
        SnapshotSizeCard(events, kept, Modifier.testTag(PerformanceTags.SNAPSHOT_SIZE))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            if (page.shown < page.total) {
                Text(stringResource(R.string.timeline_shown, page.shown, page.total), style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textTertiary)
            }
            TimelineLegend()
        }
        page.cards.forEachIndexed { index, card ->
            TimelineDayCard(card, names, Modifier.testTag(PerformanceTags.timeline(index)))
        }
    }
}

/** The size of each snapshot still kept ([kept]), over time, with restores and copies marked. */
@Composable
fun SnapshotSizeCard(events: List<TimelineEvent>, kept: Set<BackupKey>?, modifier: Modifier = Modifier) {
    val points = remember(events, kept) { snapshotSizeSeries(events, kept) }
    val markerColor = timelineColor(TimelineKind.RESTORE)
    InfoCard(modifier) {
        if (points.isEmpty()) {
            Text(stringResource(R.string.timeline_snapshot_size), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.success)
            Text(stringResource(if (kept == null) R.string.timeline_no_list else R.string.timeline_no_snapshots), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
            return@InfoCard
        }
        val largest = points.maxOf { it.y }.toLong()
        // From the oldest kept snapshot: pruned history before it has nothing to show.
        val first = points.first().x
        val last = maxOf(points.last().x, events.last().time.chartX())
        TimeSeriesChart(
            title = stringResource(R.string.timeline_snapshot_size),
            points = points,
            color = ThorSmTheme.colors.success,
            xRange = first..last,
            maxLabel = formatBytes(largest),
            minLabel = stringResource(R.string.chart_zero),
            description = pluralStringResource(R.plurals.timeline_snapshot_size_description, points.size, points.size, formatBytes(largest)),
            markers = events.filter { isRestore(it.kind) && it.time.chartX() >= first }.map { ChartMarker(it.time.chartX(), markerColor, null) },
            // Each emulator's snapshots differ in size by far, so a line between them would read as a trend.
            dotsOnly = true,
            markerTicks = true,
        )
    }
}

@Composable
private fun TimelineLegend() {
    Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        StatusPill(stringResource(R.string.timeline_legend_backup), timelineColor(TimelineKind.BACKUP))
        StatusPill(stringResource(R.string.timeline_legend_restore), timelineColor(TimelineKind.RESTORE))
        StatusPill(stringResource(R.string.timeline_legend_warning), timelineColor(TimelineKind.WARNING))
        StatusPill(stringResource(R.string.timeline_legend_error), timelineColor(TimelineKind.ERROR))
    }
}

/** One day's events, newest first. */
@Composable
fun TimelineDayCard(card: TimelineCard, names: Map<String, UiText>, modifier: Modifier = Modifier) {
    InfoCard(modifier) {
        Text(formatDay(card.day), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        card.events.forEach { TimelineRow(it, names) }
    }
}

/** A colored dot, the time, what happened and the script's own detail under it. */
@Composable
fun TimelineRow(event: TimelineEvent, names: Map<String, UiText>, modifier: Modifier = Modifier) {
    val spacing = ThorSmTheme.spacing
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        EventDot(timelineColor(event.kind), Modifier.padding(top = spacing.sm))
        Text(formatTime(event.time), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textTertiary)
        Column(Modifier.weight(1f)) {
            Text(timelineTitle(event, names), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textPrimary)
            timelineDetail(event)?.let { Text(it, style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary) }
        }
    }
}

/** A small dot in an event's color. Decorative: the row it sits in says what happened. */
@Composable
fun EventDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(ThorSmTheme.spacing.sm)
            .clip(ThorSmTheme.shapes.pill)
            .background(color),
    )
}

@Composable
fun timelineColor(kind: TimelineKind): Color {
    val colors = ThorSmTheme.colors
    return when (kind) {
        TimelineKind.BACKUP, TimelineKind.APP_BACKUP -> colors.success
        TimelineKind.RESTORE, TimelineKind.APP_RESTORE, TimelineKind.MOVE, TimelineKind.SYNC, TimelineKind.EXPORT, TimelineKind.IMPORT -> colors.accent
        TimelineKind.MISSING, TimelineKind.UNSTABLE, TimelineKind.WARNING, TimelineKind.SYNC_CONFLICT, TimelineKind.ENDED_UNEXPECTEDLY -> colors.warning
        TimelineKind.ERROR -> colors.danger
        TimelineKind.SKIPPED, TimelineKind.SYNC_WAITING -> colors.textTertiary
        TimelineKind.STARTED, TimelineKind.STOPPED, TimelineKind.OPENED, TimelineKind.CLOSED -> colors.textSecondary
    }
}

@Composable
private fun timelineTitle(event: TimelineEvent, names: Map<String, UiText>): String {
    val subject = names[event.subject]?.resolve() ?: event.subject
    val target = names[event.detail]?.resolve() ?: event.detail
    return when (event.kind) {
        TimelineKind.STARTED -> stringResource(R.string.timeline_started)
        TimelineKind.STOPPED -> stringResource(R.string.timeline_stopped)
        TimelineKind.ENDED_UNEXPECTEDLY -> stringResource(R.string.timeline_ended_unexpectedly)
        TimelineKind.OPENED -> stringResource(R.string.timeline_opened, subject)
        TimelineKind.CLOSED -> stringResource(R.string.timeline_closed, subject)
        TimelineKind.BACKUP -> stringResource(R.string.timeline_backup, subject)
        TimelineKind.APP_BACKUP -> stringResource(R.string.timeline_app_backup, subject)
        TimelineKind.SKIPPED -> stringResource(R.string.timeline_skipped, subject)
        TimelineKind.MISSING -> stringResource(R.string.timeline_missing, subject)
        TimelineKind.UNSTABLE -> stringResource(R.string.timeline_unstable, subject)
        TimelineKind.RESTORE -> stringResource(R.string.timeline_restore, subject)
        TimelineKind.APP_RESTORE -> stringResource(R.string.timeline_app_restore, subject)
        TimelineKind.MOVE -> stringResource(R.string.timeline_move, subject, target)
        TimelineKind.SYNC -> stringResource(R.string.timeline_sync, subject, target)
        TimelineKind.SYNC_WAITING -> stringResource(R.string.timeline_sync_waiting, subject)
        TimelineKind.SYNC_CONFLICT -> stringResource(R.string.timeline_sync_conflict)
        TimelineKind.EXPORT -> stringResource(R.string.timeline_export, subject)
        TimelineKind.IMPORT -> stringResource(R.string.timeline_import, subject, target)
        TimelineKind.WARNING -> stringResource(R.string.timeline_warning)
        TimelineKind.ERROR -> stringResource(R.string.timeline_error)
    }
}

/** The size and reason of a backup, else the script's own words (a skip's reason, an error's message). */
@Composable
private fun timelineDetail(event: TimelineEvent): String? = when (event.kind) {
    TimelineKind.BACKUP, TimelineKind.APP_BACKUP, TimelineKind.EXPORT -> event.bytes?.let { bytes ->
        val size = formatBytes(bytes)
        reasonLabel(event.reason)?.let { stringResource(R.string.timeline_backup_detail, size, it) } ?: size
    }
    TimelineKind.MOVE, TimelineKind.SYNC, TimelineKind.IMPORT -> null
    else -> event.detail.ifBlank { null }
}

@Composable
private fun reasonLabel(reason: String?): String? = when (reason) {
    BackupReason.MANUAL -> stringResource(R.string.timeline_reason_manual)
    BackupReason.CLOSE -> stringResource(R.string.timeline_reason_close)
    BackupReason.INTERVAL -> stringResource(R.string.timeline_reason_interval)
    BackupReason.PRE_RESTORE -> stringResource(R.string.timeline_reason_prerestore)
    BackupReason.PRE_MOVE -> stringResource(R.string.timeline_reason_premove)
    BackupReason.PRE_SYNC -> stringResource(R.string.timeline_reason_presync)
    else -> null
}

private val PREVIEW_LOG = """
    12-13 09:58:02 watch: started (pid 4120)
    12-13 10:02:11 open psp
    12-13 10:31:40 closed psp
    12-13 10:31:52 backup psp snap=20261213-103152 files=14 changed=3 bytes=4194304 reason=close
    12-13 10:40:00 skip ps2 unchanged
    12-13 11:02:30 missing gc no save folder found
    12-13 11:15:00 restore psp snap=20261213-103152 pre=20261213-111455 warn=0
    12-13 11:20:00 error psp cannot write /sdcard/SaveScript/psp
    12-13 18:40:00 skip sync g1 asterwake open
    12-13 18:52:10 backup asterwake snap=20261213-185210-presync files=3 changed=3 bytes=2097152 reason=presync
    12-13 18:52:12 sync g1 0100ABCD12345000 bananative -> asterwake pre=20261213-185210-presync files=3
    12-13 21:05:00 warn sync g1 0100ABCD12345000 conflict
    12-14 08:00:10 backup ps2 snap=20261214-080010 files=2 changed=1 bytes=16777216 reason=interval
""".trimIndent()

@ThemePreviews
@Composable
private fun EventTimelinePreview() {
    PreviewSurface {
        val events = SaveScriptLogParser(LocalDateTime.of(2026, 12, 14, 12, 0)).parse(PREVIEW_LOG).events
        EventTimeline(
            events,
            kept = events.mapNotNullTo(mutableSetOf()) { e -> e.id?.let { BackupKey(e.subject, it) } },
            names = mapOf("psp" to UiText.Raw("PPSSPP"), "bananative" to UiText.Raw("Bananative"), "asterwake" to UiText.Raw("Asterwake")),
        )
    }
}

@ThemePreviews
@Composable
private fun SnapshotSizeEmptyPreview() {
    PreviewSurface {
        SnapshotSizeCard(emptyList(), kept = null)
    }
}
