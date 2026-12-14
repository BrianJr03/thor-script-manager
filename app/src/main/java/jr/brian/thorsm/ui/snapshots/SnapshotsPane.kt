package jr.brian.thorsm.ui.snapshots

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.R
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.ui.OutcomeBanner
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.LocalFullscreen
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.scriptSwitchHint
import jr.brian.thorsm.ui.focus.focusWhenShown
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.EmulatorIcon
import jr.brian.thorsm.ui.tools.ListEntryFocus
import jr.brian.thorsm.ui.tools.ListEntryFocusEffect
import jr.brian.thorsm.ui.tools.LocalDetailsOnBottomScreen
import jr.brian.thorsm.ui.tools.emulatorName
import jr.brian.thorsm.ui.tools.rememberListEntryFocus

/**
 * The snapshot browser, replacing the pane: the emulators with snapshots, then the chosen one's snapshots, newest
 * first. A on an emulator opens its snapshots; A on a snapshot asks to restore it ([RestoreDialog]). B goes back a
 * step, then closes. Refresh makes the list again. With a bottom screen the focused snapshot's details are there; without
 * one, each snapshot gets a second line. The header scrolls away with the list.
 */
@Composable
fun SnapshotsPane(
    state: SnapshotsUiState,
    scriptName: String,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = ThorSmTheme.spacing
    val focusManager = LocalFocusManager.current
    BackHandler { onIntent(SnapshotsIntent.Back) }
    DisposableEffect(Unit) {
        onIntent(SnapshotsIntent.PaneShown(true))
        onDispose { onIntent(SnapshotsIntent.PaneShown(false)) }
    }
    // Left moves to the control beside it; with none (the first of a line, a row), back to the rail.
    val leftToRail = Modifier.onKeyEvent { e ->
        if (e.key != Key.DirectionLeft) return@onKeyEvent false
        if (e.type == KeyEventType.KeyDown && !focusManager.moveFocus(FocusDirection.Left)) onLeaveLeft()
        true
    }
    val selected = state.selected
    val app = state.selectedApp
    Column(
        modifier
            .fillMaxSize()
            .then(leftToRail)
            .padding(start = spacing.xl, end = spacing.xl, top = spacing.lg, bottom = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        val listModifier = Modifier.weight(1f).fillMaxWidth()
        val copy = state.copy
        val import = state.import
        when {
            import != null -> ImportPane(state, import, onIntent, onLeaveLeft, listModifier)
            // Its own list per app, so it starts at the top with the newest backup focused.
            app != null -> key(appFocusKey(app.packageName)) {
                AppBackupsList(state, app, scriptName, onIntent, onLeaveLeft, listModifier)
            }
            selected == null -> EmulatorsList(state, scriptName, onIntent, onLeaveLeft, listModifier)
            copy != null -> CopySavePane(state, copy, onIntent, onLeaveLeft, listModifier)
            // Its own list per emulator, so it starts at the top with the newest snapshot focused.
            else -> key(selected.id) {
                SnapshotsList(state, selected, scriptName, onIntent, onLeaveLeft, listModifier)
            }
        }
        if (copy == null && import == null) {
            val snapshots = selected != null && app == null
            GamepadHints(paneHints(snapshots || app != null, copies = snapshots && state.selectedIsPc, exports = snapshots && state.transferable))
        }
    }
    val confirmApp = state.confirmApp
    if (app != null && confirmApp != null) {
        AppRestoreDialog(
            app, confirmApp,
            onConfirm = { onIntent(SnapshotsIntent.ConfirmAppRestore) },
            onCancel = { onIntent(SnapshotsIntent.CancelAppRestore) },
        )
    }
    val confirm = state.confirm
    if (selected != null && confirm != null) {
        RestoreDialog(
            selected, confirm,
            onConfirm = { onIntent(SnapshotsIntent.ConfirmRestore) },
            onCancel = { onIntent(SnapshotsIntent.CancelRestore) },
            onExport = if (state.transferable) {
                { onIntent(SnapshotsIntent.Export(confirm.id)) }
            } else {
                null
            },
        )
    }
    val exported = state.exportResult
    if (exported is ExportResult.Done) ExportDoneDialog(exported, onClose = { onIntent(SnapshotsIntent.DismissExport) })
}

/** The emulators step: a header, the notes, then one row per emulator. Focus starts on the first one. */
@Composable
private fun EmulatorsList(
    state: SnapshotsUiState,
    scriptName: String,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val entry = rememberListEntryFocus()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val importButton = remember { FocusRequester() }
    val emulators = state.emulators
    // Focus starts on Close, and moves to the first emulator once there is one, unless the user moved on or it's
    // going back to one.
    val apps = if (state.showsApps()) state.apps else emptyList()
    ListEntryFocusEffect(entry, hasRows = emulators.isNotEmpty() || apps.isNotEmpty(), logTag = TAG, active = state.focusBack == null)
    LaunchedEffect(state.focusBack, state.canTransfer) {
        val back = state.focusBack ?: return@LaunchedEffect
        // App rows come after the emulators and the Apps label.
        val appIndex = apps.indexOfFirst { appFocusKey(it.packageName) == back }
        val index = if (appIndex >= 0) emulators.size + 1 + appIndex else emulators.indexOfFirst { it.id == back }
        if (back == IMPORT_FOCUS) {
            listState.scrollToItem(0)
            // Import waits (disabled) while the import runs: Close holds focus until it's back.
            if (!state.canTransfer) {
                entry.waiting.focusWhenShown(TAG) { "Close, while Import waits" }
                return@LaunchedEffect
            }
            importButton.focusWhenShown(TAG) { "the Import button" }
        } else if (index >= 0) {
            listState.scrollToItem((index + ROWS_START - ROW_CONTEXT).coerceAtLeast(0))
            withFrameNanos { }
            requesters.getValue(back).requestFocusOrLog(TAG) { "the row $back" }
        } else {
            entry.waiting.requestFocusOrLog(TAG) { "the snapshots list's waiting control" }
        }
        onIntent(SnapshotsIntent.FocusReturned)
    }
    LazyColumn(state = listState, modifier = modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        item(key = HEADER) {
            PaneHeader(
                title = { SectionHeader(stringResource(R.string.snapshots_title), compact = true, subtitle = stringResource(R.string.snapshots_subtitle)) },
                state = state,
                onIntent = onIntent,
                closeLabel = stringResource(R.string.action_close),
                onClose = { onIntent(SnapshotsIntent.Close) },
                closeButton = entry,
                closeTag = SnapshotsTags.CLOSE,
                importButton = importButton,
            )
        }
        item(key = NOTES) { SnapshotsNotes(state, scriptName, onIntent) }
        itemsIndexed(emulators, key = { _, emulator -> emulator.id }) { index, emulator ->
            EmulatorSnapshotsRow(
                emulator = emulator,
                onOpen = { onIntent(SnapshotsIntent.SelectEmulator(emulator.id)) },
                onFocused = { onIntent(SnapshotsIntent.FocusEmulator(emulator.id)) },
                onLeaveLeft = onLeaveLeft,
                modifier = Modifier
                    .testTag(SnapshotsTags.emulator(emulator.id))
                    .focusRequester(requesters.getOrPut(emulator.id) { FocusRequester() })
                    .then(if (index == 0) Modifier.focusRequester(entry.firstRow) else Modifier),
            )
        }
        appRows(state, scriptName, requesters, firstRow = entry.firstRow.takeIf { emulators.isEmpty() }, onIntent, onLeaveLeft)
        item(key = LIST_END) { Spacer(Modifier.height(ThorSmTheme.spacing.xs)) }
    }
}

/** The snapshots step: the emulator's header, the notes, then its snapshots, newest first and focused first. */
@Composable
private fun SnapshotsList(
    state: SnapshotsUiState,
    emulator: SnapshotEmulator,
    scriptName: String,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val twoLines = !LocalDetailsOnBottomScreen.current
    val entry = rememberListEntryFocus()
    val rowRequesters = remember { mutableMapOf<String, FocusRequester>() }
    ListEntryFocusEffect(entry, hasRows = emulator.snapshots.isNotEmpty(), logTag = TAG, active = state.focusSnapshot == null)
    LaunchedEffect(state.focusSnapshot) {
        val id = state.focusSnapshot ?: return@LaunchedEffect
        val index = emulator.snapshots.indexOfFirst { it.id == id }
        if (index >= 0) {
            listState.scrollToItem((index + ROWS_START - ROW_CONTEXT).coerceAtLeast(0))
            withFrameNanos { }
            rowRequesters.getValue(id).requestFocusOrLog(TAG) { "the imported snapshot $id" }
        }
        onIntent(SnapshotsIntent.SnapshotFocusDone)
    }
    LazyColumn(state = listState, modifier = modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        item(key = HEADER) {
            PaneHeader(
                title = { EmulatorTitle(emulator) },
                state = state,
                onIntent = onIntent,
                closeLabel = stringResource(R.string.snapshots_all_emulators),
                onClose = { onIntent(SnapshotsIntent.Back) },
                closeButton = entry,
                closeTag = SnapshotsTags.ALL_EMULATORS,
            )
        }
        item(key = NOTES) { SnapshotsNotes(state, scriptName, onIntent) }
        items(emulator.snapshots, key = { it.id }) { snapshot ->
            SnapshotRow(
                emulator = emulator,
                snapshot = snapshot,
                twoLines = twoLines,
                onRestore = { onIntent(SnapshotsIntent.AskRestore(snapshot.id)) },
                onFocused = { onIntent(SnapshotsIntent.FocusSnapshot(snapshot.id)) },
                onLeaveLeft = onLeaveLeft,
                modifier = Modifier
                    .testTag(SnapshotsTags.snapshot(snapshot.id))
                    .then(if (snapshot == emulator.snapshots.first()) Modifier.focusRequester(entry.firstRow) else Modifier),
                onCopy = if (state.selectedIsPc && CopyFlow.start(emulator, snapshot.id) != null) {
                    { onIntent(SnapshotsIntent.OpenCopy(snapshot.id)) }
                } else {
                    null
                },
                onExport = if (state.transferable) {
                    { onIntent(SnapshotsIntent.Export(snapshot.id)) }
                } else {
                    null
                },
                focusRequester = rowRequesters.getOrPut(snapshot.id) { FocusRequester() },
            )
        }
        item(key = LIST_END) { Spacer(Modifier.height(ThorSmTheme.spacing.xs)) }
    }
}

/** The emulator's icon, "Dolphin snapshots" and how many it has. */
@Composable
private fun EmulatorTitle(emulator: SnapshotEmulator) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        EmulatorIcon(emulator.emulator)
        SectionHeader(
            stringResource(R.string.snapshots_emulator_title, emulatorName(emulator.emulator)),
            compact = true,
            subtitle = pluralStringResource(R.plurals.snapshots_emulator_subtitle, emulator.snapshots.size, emulator.snapshots.size),
        )
    }
}

/** The title, then Close (or All emulators) and Refresh. Refresh waits while a command runs or without root. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaneHeader(
    title: @Composable () -> Unit,
    state: SnapshotsUiState,
    onIntent: (SnapshotsIntent) -> Unit,
    closeLabel: String,
    onClose: () -> Unit,
    closeButton: ListEntryFocus,
    closeTag: String,
    importButton: FocusRequester? = null,
) {
    val spacing = ThorSmTheme.spacing
    Column(Modifier.fillMaxWidth().padding(bottom = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        title()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ThorButton(closeLabel, onClose, closeButton.waitingModifier.testTag(closeTag), focusRequester = closeButton.waiting)
            ThorButton(
                stringResource(R.string.action_refresh), { onIntent(SnapshotsIntent.Refresh) }, Modifier.testTag(SnapshotsTags.REFRESH),
                kind = ButtonKind.Primary,
                enabled = !state.loading && !state.busy && !state.rootMissing,
            )
            importButton?.let {
                ThorButton(
                    stringResource(R.string.snapshots_import), { onIntent(SnapshotsIntent.OpenImport) }, Modifier.testTag(SnapshotsTags.IMPORT),
                    enabled = state.canTransfer,
                    focusRequester = it,
                )
            }
        }
    }
}

/**
 * Under the header: the running restore, the last restore's result, whether the list is being made, why it couldn't
 * be, that restoring needs root, and why there's nothing to show.
 */
@Composable
internal fun SnapshotsNotes(state: SnapshotsUiState, scriptName: String, onIntent: (SnapshotsIntent) -> Unit) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Column(Modifier.fillMaxWidth().padding(bottom = ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        state.restoring?.let { RestoringNote(state, it.emulator, takenAt(it)) }
        state.restoringApp?.let { AppRestoringNote(state, it) }
        TransferNote(state, onIntent)
        CopyResultNote(state.copying, state.copyResult)
        state.outcome?.let { outcome ->
            val appNames = state.apps.mapNotNull { app -> app.label?.let { app.packageName to it } }.toMap()
            OutcomeBanner(outcome, appNames = appNames, onDismiss = { onIntent(SnapshotsIntent.DismissOutcome) })
        }
        if (state.loading) {
            val text = if (state.emulators.isEmpty()) R.string.snapshots_loading else R.string.snapshots_refreshing
            Text(stringResource(text), style = body, color = colors.accent, modifier = announced)
        }
        state.error?.let { Text(it.resolve(), style = body, color = colors.danger, modifier = announced) }
        if (state.rootMissing) Text(stringResource(R.string.snapshots_restore_needs_root), style = body, color = colors.warning)
        if (state.available && state.listed && !state.transferable) {
            Text(stringResource(R.string.snapshots_transfer_unavailable), style = body, color = colors.textSecondary)
        }
        if (!state.loading && state.emulators.isEmpty() && state.apps.isEmpty() && state.error == null) {
            val empty = if (state.listed) stringResource(R.string.snapshots_empty, scriptName) else stringResource(R.string.snapshots_no_list)
            Text(empty, style = body, color = colors.textSecondary)
        }
    }
}

/** "Putting back the Dolphin snapshot from Dec 9…", and that the emulator closes and the saves are kept first. */
@Composable
private fun RestoringNote(state: SnapshotsUiState, emulatorId: String, taken: String) {
    val colors = ThorSmTheme.colors
    val name = state.emulators.firstOrNull { it.id == emulatorId }?.let { emulatorName(it.emulator) } ?: emulatorId
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text(stringResource(R.string.snapshots_restoring, name, taken), style = ThorSmTheme.type.subtitle, color = colors.accent)
        Text(stringResource(R.string.snapshots_restoring_body, name), style = ThorSmTheme.type.body, color = colors.textSecondary)
    }
}

/**
 * A opens an emulator or asks to restore a snapshot, X copies a save ([copies]: a PC app's snapshots), Select exports
 * one ([exports]), B goes back,
 * L1/R1 change section, L2/R2 change script (with more than one), Y is full screen.
 */
@Composable
private fun paneHints(snapshots: Boolean, copies: Boolean, exports: Boolean): List<GamepadHint> = listOfNotNull(
    GamepadHint(stringResource(R.string.glyph_a), stringResource(if (snapshots) R.string.hint_restore else R.string.hint_select)),
    if (snapshots && copies) GamepadHint(stringResource(R.string.glyph_x), stringResource(R.string.hint_copy_save)) else null,
    if (snapshots && exports) GamepadHint(stringResource(R.string.glyph_select), stringResource(R.string.hint_export)) else null,
    GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_back)),
    GamepadHint(stringResource(R.string.glyph_shoulders), stringResource(R.string.hint_section)),
    scriptSwitchHint(),
    GamepadHint(
        stringResource(R.string.glyph_y),
        stringResource(if (LocalFullscreen.current) R.string.hint_exit_fullscreen else R.string.hint_fullscreen),
    ),
)

private const val TAG = "SnapshotsPane"

/** The header and notes come before the rows. */
private const val ROWS_START = 2

/** Rows kept above a row focus goes back to, so it doesn't land on the very top edge. */
private const val ROW_CONTEXT = 1

// List keys of the items that aren't rows; ids never hold a NUL, so they can't clash.
private const val HEADER = "\u0000header"
private const val NOTES = "\u0000notes"
private const val LIST_END = "\u0000end"

/** Light and dark at about the size of the Thor's top screen next to the rail. */
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 440)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 440)
private annotation class PanePreviews

@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 440, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 440, fontScale = 2f)
private annotation class PaneLargeFontPreviews

private val previewState = SnapshotsUiState(available = true, folder = "v0.1.4", open = true, listed = true, emulators = PreviewSnapshots.emulators)

@PanePreviews
@Composable
private fun SnapshotsPaneEmulatorsPreview() {
    PreviewSurface { SnapshotsPane(previewState, "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}

/** On the Thor: the details are on the bottom screen, so each snapshot keeps to one line. */
@PanePreviews
@Composable
private fun SnapshotsPaneSnapshotsPreview() {
    PreviewSurface {
        val outcome = CommandOutcome.Done(
            "v0.1.4",
            SaveScriptCommands.RESTORE,
            StatusFile(null, "restore: dolphin 2026-12-09_222144 put back (186 files), pre-restore snapshot 2026-12-09_224045-prerestore", false, ""),
        )
        CompositionLocalProvider(LocalDetailsOnBottomScreen provides true) {
            SnapshotsPane(previewState.copy(selected = PreviewSnapshots.emulator, outcome = outcome), "SaveScript", onIntent = {}, onLeaveLeft = {})
        }
    }
}

/** On a single screen each snapshot gets a second line; here while one is put back. */
@PanePreviews
@Composable
private fun SnapshotsPaneSingleScreenPreview() {
    PreviewSurface {
        SnapshotsPane(
            previewState.copy(selected = PreviewSnapshots.emulator, restoring = PreviewSnapshots.snapshots[1], busy = true),
            "SaveScript",
            onIntent = {},
            onLeaveLeft = {},
        )
    }
}

@PanePreviews
@Composable
private fun SnapshotsPaneEmptyPreview() {
    PreviewSurface { SnapshotsPane(previewState.copy(emulators = emptyList()), "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}

@PaneLargeFontPreviews
@Composable
private fun SnapshotsPaneLargeFontPreview() {
    PreviewSurface { SnapshotsPane(previewState.copy(selected = PreviewSnapshots.emulator), "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}

@PaneLargeFontPreviews
@Composable
private fun SnapshotsPaneEmulatorsLargeFontPreview() {
    PreviewSurface { SnapshotsPane(previewState, "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}

private val previewAppsState = previewState.copy(appsAvailable = true, appKeep = 3, apps = PreviewAppSnapshots.apps)

/** The emulators, then the backed-up apps under Apps. */
@PanePreviews
@Composable
private fun SnapshotsPaneAppsPreview() {
    PreviewSurface { SnapshotsPane(previewAppsState, "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}

/** One app's backups on a single screen, while one is put back. */
@PanePreviews
@Composable
private fun SnapshotsPaneAppBackupsPreview() {
    PreviewSurface {
        val app = PreviewAppSnapshots.gameHub
        SnapshotsPane(previewAppsState.copy(selectedApp = app, restoringApp = app.backups[1], busy = true), "SaveScript", onIntent = {}, onLeaveLeft = {})
    }
}

@PaneLargeFontPreviews
@Composable
private fun SnapshotsPaneAppBackupsLargeFontPreview() {
    PreviewSurface { SnapshotsPane(previewAppsState.copy(selectedApp = PreviewAppSnapshots.gone), "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}
