package jr.brian.thorsm.ui.tools.sync

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.EmulatorIcon
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.emulatorName
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * One linked game: its name first and biggest, its status pill, the two apps it links and when it last synced, what
 * went wrong or was undone, then its actions. Choose save shows while it needs a look, Sync now when it failed, Undo
 * last sync while there's a sync to undo. The row isn't focusable; its buttons are, the first one taking [firstButton].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncGroupRow(
    row: SyncGroupRow,
    enabled: Boolean,
    onIntent: (SyncIntent) -> Unit,
    modifier: Modifier = Modifier,
    firstButton: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val needsLook = row.status == SyncRowStatus.NEEDS_LOOK
    val failed = row.status == SyncRowStatus.FAILED
    Column(
        modifier
            .fillMaxWidth()
            .border(spacing.border, if (needsLook) colors.warning else colors.border, ThorSmTheme.shapes.control)
            .padding(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                row.name, Modifier.weight(1f), style = ThorSmTheme.type.subtitle, color = colors.textPrimary,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            SyncStatusPill(row.status, Modifier.pillInRow())
        }
        LinkedAppsStrip(row.members)
        Text(lastSyncText(row), style = ThorSmTheme.type.caption, color = colors.textTertiary)
        SyncRowNote(row)
        val actions = rowActions(row, needsLook, failed)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            actions.forEachIndexed { index, action ->
                ThorButton(
                    action.label, { onIntent(action.intent) }, Modifier.testTag(action.tag),
                    kind = if (action.primary) ButtonKind.Primary else ButtonKind.Secondary,
                    enabled = enabled,
                    focusRequester = firstButton.takeIf { index == 0 },
                )
            }
        }
    }
}

/** One button on a row. */
private class RowAction(val label: String, val intent: SyncIntent, val tag: String, val primary: Boolean = false)

@Composable
private fun rowActions(row: SyncGroupRow, needsLook: Boolean, failed: Boolean): List<RowAction> = buildList {
    if (needsLook) add(RowAction(stringResource(R.string.sync_choose), SyncIntent.OpenConflict(row.id), SyncTags.choose(row.id), primary = true))
    row.retrySource?.takeIf { failed }?.let {
        add(RowAction(stringResource(R.string.sync_now), SyncIntent.PickWinner(row.id, it), SyncTags.syncNow(row.id), primary = true))
    }
    if (row.undo != null && !row.undone && !needsLook) add(RowAction(stringResource(R.string.sync_undo), SyncIntent.AskUndo(row.id), SyncTags.undo(row.id)))
    add(
        RowAction(
            stringResource(if (row.paused) R.string.sync_resume else R.string.sync_pause),
            SyncIntent.SetPaused(row.id, !row.paused), SyncTags.pause(row.id),
        ),
    )
    add(RowAction(stringResource(R.string.sync_unlink), SyncIntent.AskUnlink(row.id), SyncTags.unlink(row.id)))
}

/** Needs a look (gold), why it failed (danger), or that Undo put the old save back. Announced as it changes. */
@Composable
private fun SyncRowNote(row: SyncGroupRow) {
    val colors = ThorSmTheme.colors
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    val body = ThorSmTheme.type.body
    when {
        row.status == SyncRowStatus.NEEDS_LOOK -> Text(needsLookText(row), announced, style = body, color = colors.warning)
        row.status == SyncRowStatus.FAILED -> Text(failedText(row), announced, style = body, color = colors.danger)
        row.undone -> Text(stringResource(R.string.sync_undone, memberName(row, row.undo?.first)), announced, style = body, color = colors.success)
    }
}

/** Why the game waits for a choice: the last sync was undone, a save looked smaller (A17), or both have new progress. */
@Composable
private fun needsLookText(row: SyncGroupRow): String = when (row.knownReason) {
    SyncReason.UNDONE -> stringResource(R.string.sync_needs_look_undone)
    SyncReason.SHRINK -> stringResource(R.string.sync_needs_look_shrink, memberName(row, row.smallerApp))
    else -> stringResource(R.string.sync_needs_look_note)
}

/** Why the last sync failed: excluded files in ThorSM's words, SaveScript's reason, or that both saves are unchanged. */
@Composable
private fun failedText(row: SyncGroupRow): String = when {
    row.knownReason == SyncReason.EXCLUDED_FILES -> stringResource(R.string.sync_failed_excluded)
    row.reason != null -> stringResource(R.string.sync_failed_reason, row.reason)
    else -> stringResource(R.string.sync_failed_no_reason)
}

/** "Last synced Dec 16 14:02, Banana Native to Asterwake", or not synced yet. */
@Composable
private fun lastSyncText(row: SyncGroupRow): String {
    val time = row.lastTime ?: return stringResource(R.string.sync_never)
    return stringResource(R.string.sync_last, formatEpoch(time), memberName(row, row.lastSource), memberName(row, row.lastTarget))
}

/** What to call the member [id] of [row]. */
@Composable
internal fun memberName(row: SyncGroupRow, id: String?): String =
    row.members.firstOrNull { it.id == id }?.let { syncAppName(it) } ?: id?.let { familyName(it) }.orEmpty()

/**
 * What to call [app]: its installed app's name, else the family app's own name from resources, never a bare id for
 * Banana Native or Asterwake.
 */
@Composable
fun syncAppName(app: WatchedEmulator): String = if (app.installed) emulatorName(app) else familyName(app.id)

@Composable
private fun familyName(id: String): String = FAMILY_NAMES[id]?.let { stringResource(it) } ?: id

private val FAMILY_NAMES = mapOf("bananative" to R.string.sync_app_bananative, "asterwake" to R.string.sync_app_asterwake)

/** [seconds] since 1970 as the app's date and time. */
internal fun formatEpoch(seconds: Long): String =
    formatDateTime(LocalDateTime.ofInstant(Instant.ofEpochSecond(seconds), ZoneId.systemDefault()))

/** The apps a group links, side by side with the sync mark between them. Read out as one line. */
@Composable
fun LinkedAppsStrip(members: List<WatchedEmulator>, modifier: Modifier = Modifier) {
    val spacing = ThorSmTheme.spacing
    val description = stringResource(R.string.sync_linked_apps, members.map { syncAppName(it) }.joinToString())
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        members.forEachIndexed { index, member ->
            if (index > 0) Icon(Icons.Filled.SyncAlt, contentDescription = null, tint = ThorSmTheme.colors.textTertiary)
            SyncMemberChip(member)
        }
    }
}

/** One app of a group: its icon and name, or its name muted with "(not installed)". */
@Composable
fun SyncMemberChip(app: WatchedEmulator, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        EmulatorIcon(app)
        Text(
            if (app.installed) syncAppName(app) else stringResource(R.string.sync_app_not_installed, syncAppName(app)),
            style = ThorSmTheme.type.body,
            color = if (app.installed) colors.textPrimary else colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A group's status. Gold only for Needs a look, the danger color only for Failed, success green for In sync and the
 * accent while syncing; the rest stay neutral. A change cross-fades (it snaps with reduced motion) and is announced.
 */
@Composable
fun SyncStatusPill(status: SyncRowStatus, modifier: Modifier = Modifier) {
    Crossfade(status, modifier.semantics { liveRegion = LiveRegionMode.Polite }, animationSpec = ThorSmTheme.motion.standard(), label = "syncStatus") {
        StatusPill(stringResource(statusLabel(it)), statusColor(it))
    }
}

private fun statusLabel(status: SyncRowStatus): Int = when (status) {
    SyncRowStatus.IN_SYNC -> R.string.sync_status_in_sync
    SyncRowStatus.SYNCING -> R.string.sync_status_syncing
    SyncRowStatus.WAITING -> R.string.sync_status_waiting
    SyncRowStatus.NEEDS_LOOK -> R.string.sync_status_needs_look
    SyncRowStatus.FAILED -> R.string.sync_status_failed
    SyncRowStatus.PAUSED -> R.string.sync_status_paused
    SyncRowStatus.NOT_CHECKED -> R.string.sync_status_not_checked
}

@Composable
private fun statusColor(status: SyncRowStatus): Color {
    val colors = ThorSmTheme.colors
    return when (status) {
        SyncRowStatus.IN_SYNC -> colors.success
        SyncRowStatus.SYNCING -> colors.accent
        SyncRowStatus.NEEDS_LOOK -> colors.warning
        SyncRowStatus.FAILED -> colors.danger
        SyncRowStatus.WAITING -> colors.textSecondary
        SyncRowStatus.PAUSED, SyncRowStatus.NOT_CHECKED -> colors.textTertiary
    }
}

@ThemePreviews
@Composable
private fun SyncGroupRowPreview() {
    PreviewSurface { SyncGroupRow(PreviewSync.rows[1], enabled = true, onIntent = {}) }
}

@ThemePreviews
@Composable
private fun SyncGroupRowFailedPreview() {
    PreviewSurface { SyncGroupRow(PreviewSync.failedRow, enabled = true, onIntent = {}) }
}

@ThemePreviews
@Composable
private fun SyncGroupRowShrinkPreview() {
    PreviewSurface { SyncGroupRow(PreviewSync.shrinkRow, enabled = true, onIntent = {}) }
}

@ThemePreviews
@Composable
private fun LinkedAppsStripPreview() {
    PreviewSurface { LinkedAppsStrip(PreviewSync.apps) }
}

@ThemePreviews
@Composable
private fun SyncMemberChipPreview() {
    PreviewSurface { SyncMemberChip(PreviewSync.asterwake.copy(label = null)) }
}

@ThemePreviews
@Composable
private fun SyncStatusPillsPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            SyncRowStatus.entries.forEach { SyncStatusPill(it) }
        }
    }
}
