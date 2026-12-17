package jr.brian.thorsm.ui.tools.sync

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.focus.focusWhenShown
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Tools' Linked games card, under Watched emulators: what linking does, why it can't yet (checking, an old SaveScript,
 * an app not installed), notes when nothing syncs right now (sync off, the watcher stopped), then one row per linked
 * game and Link a game. With no links it explains with an example. [notificationsOff]: Android hides the sync toasts. Unlink and Undo ask first. Focus goes where
 * [SyncUiState.focus] says once the buttons can take it: the row's first button, else Link a game, else any row's.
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
    notificationsOff: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val rowsEnabled = enabled && !state.busy
    val link = linkButton ?: remember { FocusRequester() }
    val rowFocus = remember { mutableMapOf<String, FocusRequester>() }
    SyncFocusEffect(state, link, rowFocus, linkEnabled = enabled && state.canLink, rowsEnabled = rowsEnabled, onIntent = onIntent)
    ControlsCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.sync_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(syncBody(state, scriptName), style = ThorSmTheme.type.body, color = colors.textSecondary)
        SyncNotes(state, scriptName, confFile)
        if (notificationsOff) SyncNotificationsOffNote(scriptName, onOpenNotificationSettings)
        if (state.supported == true && state.groups.isEmpty() && state.canLink) {
            Text(stringResource(R.string.sync_empty), style = ThorSmTheme.type.body, color = colors.textSecondary)
        }
        SyncMessage(state, onIntent)
        LinkedLine(state)
        if (state.groups.isNotEmpty()) {
            Column(Modifier.padding(vertical = spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                state.groups.forEach { row ->
                    key(row.id) { SyncGroupRow(row, rowsEnabled, onIntent, firstButton = rowFocus.getOrPut(row.id) { FocusRequester() }) }
                }
            }
        }
        if (state.supported == true) {
            ThorButton(
                stringResource(R.string.sync_link_game), { onIntent(SyncIntent.OpenEditor) }, Modifier.testTag(SyncTags.LINK_GAME),
                kind = ButtonKind.Primary, enabled = enabled && state.canLink, focusRequester = link,
            )
        }
    }
    state.group(state.confirmUnlink)?.let { row ->
        SyncUnlinkDialog(row, scriptName, onConfirm = { onIntent(SyncIntent.ConfirmUnlink) }, onCancel = { onIntent(SyncIntent.CancelUnlink) })
    }
    state.group(state.confirmUndo)?.let { row ->
        SyncUndoDialog(row, scriptName, onConfirm = { onIntent(SyncIntent.ConfirmUndo) }, onCancel = { onIntent(SyncIntent.CancelUndo) })
    }
}

/**
 * Puts focus where [SyncUiState.focus] asks once the card's buttons can take it (not while a sync runs and they're off):
 * the row's first button, else Link a game when it's on, else the first row's first button. Then reports it done.
 */
@Composable
private fun SyncFocusEffect(
    state: SyncUiState,
    link: FocusRequester,
    rowFocus: Map<String, FocusRequester>,
    linkEnabled: Boolean,
    rowsEnabled: Boolean,
    onIntent: (SyncIntent) -> Unit,
) {
    val target = state.focus
    LaunchedEffect(target, rowsEnabled, linkEnabled) {
        if (target == null) return@LaunchedEffect
        val row = (target as? SyncFocus.Row)?.id?.takeIf { id -> state.groups.any { it.id == id } }?.let { rowFocus[it] }
        val order = buildList {
            if (rowsEnabled) row?.let(::add)
            if (linkEnabled) add(link)
            if (rowsEnabled) state.groups.mapNotNull { rowFocus[it.id] }.forEach(::add)
        }
        // Nothing can take focus yet (a sync runs): wait for the buttons to turn on again.
        if (order.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        if (!order.first().focusWhenShown(TAG) { "the Linked games card's $target" }) {
            order.drop(1).any { it.requestFocusOrLog(TAG, logRefused = false) { "a Linked games fallback" } }
        }
        onIntent(SyncIntent.FocusDone)
    }
}

/** An error, announced, with Dismiss under it. */
@Composable
private fun SyncMessage(state: SyncUiState, onIntent: (SyncIntent) -> Unit) {
    val message = state.message ?: return
    Text(
        message.resolve(), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.danger,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    ThorButton(stringResource(R.string.action_dismiss), { onIntent(SyncIntent.DismissMessage) }, Modifier.testTag(SyncTags.DISMISS))
}

/** "Mario Kart World is linked..." once after Link, fading in (it snaps with reduced motion). */
@Composable
private fun ColumnScope.LinkedLine(state: SyncUiState) {
    val row = state.group(state.linked)
    val motion = ThorSmTheme.motion
    AnimatedVisibility(row != null, enter = fadeIn(motion.standard()), exit = fadeOut(motion.quick())) {
        Text(
            row?.let { stringResource(R.string.sync_linked_done, it.name) }.orEmpty(),
            style = ThorSmTheme.type.body,
            color = ThorSmTheme.colors.success,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/**
 * Undo the last sync of [row]? Its target app gets the save it had before, and [scriptName] holds the game until a save
 * is picked (A10). Cancel has the first focus.
 */
@Composable
fun SyncUndoDialog(row: SyncGroupRow, scriptName: String, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val target = memberName(row, row.undo?.first)
    ThorDialog(
        title = stringResource(R.string.sync_undo_title),
        confirm = DialogAction(stringResource(R.string.sync_undo), onConfirm, ButtonKind.Primary),
        onDismiss = onCancel,
        modifier = modifier,
        dismiss = DialogAction(stringResource(R.string.action_cancel), onCancel),
        focusDismiss = true,
    ) {
        DialogText(stringResource(R.string.sync_undo_body, target, scriptName))
    }
}

/** "Keep one game's save the same in Banana Native and Asterwake...", named after the family's apps. */
@Composable
private fun syncBody(state: SyncUiState, scriptName: String): String {
    val first = state.apps.getOrNull(0)?.let { syncAppName(it) }.orEmpty()
    val second = state.apps.getOrNull(1)?.let { syncAppName(it) }.orEmpty()
    return stringResource(R.string.sync_body, first, second, scriptName)
}

/** Why nothing can be linked or synced right now, most blocking first. Each is plain text, not focusable. */
@Composable
private fun SyncNotes(state: SyncUiState, scriptName: String, confFile: String) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    when {
        state.supported == null && state.folder != null ->
            Text(stringResource(R.string.sync_checking, scriptName), style = body, color = colors.textSecondary)
        state.supported == false -> Text(stringResource(R.string.sync_needs_update, scriptName), style = body, color = colors.textSecondary)
        !state.appsInstalled && state.apps.isNotEmpty() -> Text(
            stringResource(R.string.sync_apps_missing, state.missingApps.map { syncAppName(it) }.joinToString()),
            style = body,
            color = colors.textSecondary,
        )
    }
    if (state.supported == true) {
        if (!state.masterOn) Text(stringResource(R.string.sync_master_off, confFile), style = body, color = colors.textSecondary)
        if (state.groups.isNotEmpty() && state.watcherRunning == false) {
            Text(stringResource(R.string.sync_watcher_off, scriptName), style = body, color = colors.textSecondary)
        }
    }
}

/** Android hides ThorSM's toasts while its notifications are off, so [scriptName]'s sync messages can't show. */
@Composable
private fun SyncNotificationsOffNote(scriptName: String, onOpenSettings: () -> Unit) {
    Text(
        stringResource(R.string.sync_notifications_off, scriptName),
        style = ThorSmTheme.type.body,
        color = ThorSmTheme.colors.warning,
    )
    ThorButton(
        stringResource(R.string.action_open_notification_settings), onOpenSettings, Modifier.testTag(SyncTags.OPEN_NOTIFICATION_SETTINGS),
    )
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

private const val TAG = "SyncGroupsCard"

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
private fun SyncGroupsCardNotificationsOffPreview() {
    PreviewSurface {
        SyncGroupsCard(PreviewSync.state, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}, notificationsOff = true)
    }
}

@ThemePreviews
@Composable
private fun SyncGroupsCardMessagePreview() {
    PreviewSurface { SyncGroupsCard(PreviewSync.withMessage, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}) }
}
