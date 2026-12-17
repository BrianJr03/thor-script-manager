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
import androidx.compose.runtime.key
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
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorDialog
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
 * Tools' Sync groups card, under Watched emulators: what linking does, why it can't yet (an old SaveScript, an app not
 * installed), notes when nothing syncs right now (sync off, the watcher stopped), then one row per linked game and Link
 * a game. With no links it explains with an example. Unlink asks first ([SyncUnlinkDialog]).
 */
@Composable
fun SyncGroupsCard(
    state: SyncUiState,
    scriptName: String,
    confFile: String,
    enabled: Boolean,
    onIntent: (SyncIntent) -> Unit,
    modifier: Modifier = Modifier,
    linkButton: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.sync_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(syncBody(state, scriptName), style = body, color = colors.textSecondary)
        SyncNotes(state, scriptName, confFile)
        if (state.supported == true && state.groups.isEmpty()) {
            Text(stringResource(R.string.sync_empty), style = body, color = colors.textSecondary)
        }
        state.message?.let { message ->
            Text(message.resolve(), style = body, color = colors.danger, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (state.groups.isNotEmpty()) {
            Column(Modifier.padding(vertical = spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                state.groups.forEach { row -> key(row.id) { SyncGroupRow(row, enabled && !state.busy, onIntent) } }
            }
        }
        if (state.supported == true) {
            ThorButton(
                stringResource(R.string.sync_link_game), { onIntent(SyncIntent.OpenEditor) }, Modifier.testTag(SyncTags.LINK_GAME),
                kind = ButtonKind.Primary, enabled = enabled && state.canLink, focusRequester = linkButton,
            )
        }
    }
    state.group(state.confirmUnlink)?.let { row ->
        SyncUnlinkDialog(row, scriptName, onConfirm = { onIntent(SyncIntent.ConfirmUnlink) }, onCancel = { onIntent(SyncIntent.CancelUnlink) })
    }
    state.group(state.confirmUndo)?.let { row ->
        SyncUndoDialog(row, onConfirm = { onIntent(SyncIntent.ConfirmUndo) }, onCancel = { onIntent(SyncIntent.CancelUndo) })
    }
}

/** Undo the last sync of [row]? Its target app gets the save it had before. Cancel has the first focus. */
@Composable
fun SyncUndoDialog(row: SyncGroupRow, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val target = memberName(row, row.undo?.first)
    ThorDialog(
        title = stringResource(R.string.sync_undo_title),
        confirm = DialogAction(stringResource(R.string.sync_undo), onConfirm, ButtonKind.Primary),
        onDismiss = onCancel,
        modifier = modifier,
        dismiss = DialogAction(stringResource(R.string.action_cancel), onCancel),
        focusDismiss = true,
    ) {
        DialogText(stringResource(R.string.sync_undo_body, target))
    }
}

/** "Keep one game's save the same in Banana Native and Asterwake...", named after the family's apps. */
@Composable
private fun syncBody(state: SyncUiState, scriptName: String): String {
    val first = state.apps.getOrNull(0)?.let { emulatorName(it) }.orEmpty()
    val second = state.apps.getOrNull(1)?.let { emulatorName(it) }.orEmpty()
    return stringResource(R.string.sync_body, first, second, scriptName)
}

/** Why nothing can be linked or synced right now, most blocking first. Each is plain text, not focusable. */
@Composable
private fun SyncNotes(state: SyncUiState, scriptName: String, confFile: String) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    when {
        state.supported == false -> Text(stringResource(R.string.sync_needs_update, scriptName), style = body, color = colors.textSecondary)
        state.supported == true && !state.appsInstalled && state.apps.isNotEmpty() -> Text(
            stringResource(R.string.sync_apps_missing, state.missingApps.map { emulatorName(it) }.joinToString()),
            style = body,
            color = colors.textSecondary,
        )
    }
    if (state.supported == true && state.groups.isNotEmpty()) {
        if (!state.masterOn) Text(stringResource(R.string.sync_master_off, confFile), style = body, color = colors.textSecondary)
        if (state.watcherRunning == false) Text(stringResource(R.string.sync_watcher_off, scriptName), style = body, color = colors.textSecondary)
    }
}

/**
 * One linked game: its name first and biggest, its status pill, the two apps it links and when it last synced, then
 * its actions. Choose save shows only while it needs a look. The row itself isn't focusable; its buttons are.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncGroupRow(row: SyncGroupRow, enabled: Boolean, onIntent: (SyncIntent) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.control
    val needsLook = row.status == SyncRowStatus.NEEDS_LOOK
    Column(
        modifier
            .fillMaxWidth()
            .border(spacing.border, if (needsLook) colors.warning else colors.border, shape)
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
        if (needsLook) Text(stringResource(R.string.sync_needs_look_note), style = ThorSmTheme.type.body, color = colors.warning)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            if (needsLook) {
                ThorButton(
                    stringResource(R.string.sync_choose), { onIntent(SyncIntent.OpenConflict(row.id)) }, Modifier.testTag(SyncTags.choose(row.id)),
                    kind = ButtonKind.Primary, enabled = enabled,
                )
            }
            if (row.undo != null && !needsLook) {
                ThorButton(
                    stringResource(R.string.sync_undo), { onIntent(SyncIntent.AskUndo(row.id)) }, Modifier.testTag(SyncTags.undo(row.id)),
                    enabled = enabled,
                )
            }
            ThorButton(
                stringResource(if (row.paused) R.string.sync_resume else R.string.sync_pause),
                { onIntent(SyncIntent.SetPaused(row.id, !row.paused)) }, Modifier.testTag(SyncTags.pause(row.id)), enabled = enabled,
            )
            ThorButton(
                stringResource(R.string.sync_unlink), { onIntent(SyncIntent.AskUnlink(row.id)) }, Modifier.testTag(SyncTags.unlink(row.id)),
                enabled = enabled,
            )
        }
    }
}

/** "Last synced Dec 16 14:02, Banana Native to Asterwake", or not synced yet. */
@Composable
private fun lastSyncText(row: SyncGroupRow): String {
    val time = row.lastTime ?: return stringResource(R.string.sync_never)
    return stringResource(R.string.sync_last, formatEpoch(time), memberName(row, row.lastSource), memberName(row, row.lastTarget))
}

@Composable
private fun memberName(row: SyncGroupRow, id: String?): String =
    row.members.firstOrNull { it.id == id }?.let { emulatorName(it) } ?: id.orEmpty()

/** [seconds] since 1970 as the app's date and time. */
internal fun formatEpoch(seconds: Long): String =
    formatDateTime(LocalDateTime.ofInstant(Instant.ofEpochSecond(seconds), ZoneId.systemDefault()))

/** The apps a group links, side by side with the sync mark between them. Read out as one line. */
@Composable
fun LinkedAppsStrip(members: List<WatchedEmulator>, modifier: Modifier = Modifier) {
    val spacing = ThorSmTheme.spacing
    val description = stringResource(R.string.sync_linked_apps, members.map { emulatorName(it) }.joinToString())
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

/** One app of a group: its icon and name, or its id muted when it isn't installed. */
@Composable
fun SyncMemberChip(app: WatchedEmulator, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        EmulatorIcon(app)
        Text(
            if (app.installed) emulatorName(app) else stringResource(R.string.sync_app_not_installed, app.id),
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

/** Unlink [row]? Says no save is touched. Cancel has the first focus, since Unlink stops the sync. */
@Composable
fun SyncUnlinkDialog(row: SyncGroupRow, scriptName: String, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    ThorDialog(
        title = stringResource(R.string.sync_unlink_title, row.name),
        confirm = DialogAction(stringResource(R.string.sync_unlink), onConfirm, ButtonKind.Danger),
        onDismiss = onCancel,
        modifier = modifier,
        dismiss = DialogAction(stringResource(R.string.action_cancel), onCancel),
        focusDismiss = true,
    ) {
        DialogText(stringResource(R.string.sync_unlink_body, scriptName))
    }
}

@ThemePreviews
@Composable
private fun SyncGroupsCardPreview() {
    PreviewSurface { SyncGroupsCard(PreviewSync.state, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}) }
}

@ThemePreviews
@Composable
private fun SyncGroupsCardEmptyPreview() {
    PreviewSurface { SyncGroupsCard(PreviewSync.empty, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}) }
}

@ThemePreviews
@Composable
private fun SyncGroupsCardTooOldPreview() {
    PreviewSurface { SyncGroupsCard(PreviewSync.tooOld, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}) }
}

@ThemePreviews
@Composable
private fun SyncGroupsCardAppMissingPreview() {
    PreviewSurface { SyncGroupsCard(PreviewSync.appMissing, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}) }
}

@ThemePreviews
@Composable
private fun SyncGroupsCardStoppedPreview() {
    PreviewSurface { SyncGroupsCard(PreviewSync.stopped, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}) }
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

@ThemePreviews
@Composable
private fun SyncGroupRowPreview() {
    PreviewSurface { SyncGroupRow(PreviewSync.rows[1], enabled = true, onIntent = {}) }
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
