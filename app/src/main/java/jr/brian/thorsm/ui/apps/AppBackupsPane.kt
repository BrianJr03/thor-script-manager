package jr.brian.thorsm.ui.apps

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.LocalFullscreen
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorTextField
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.GamesLoadingIndicator
import jr.brian.thorsm.ui.tools.GamesUpdatingBar
import jr.brian.thorsm.ui.tools.LARGE_FONT_SCALE
import jr.brian.thorsm.ui.tools.ListEntryFocus
import jr.brian.thorsm.ui.tools.ListEntryFocusEffect
import jr.brian.thorsm.ui.tools.LocalDetailsOnBottomScreen
import jr.brian.thorsm.ui.tools.rememberListEntryFocus
import kotlinx.coroutines.launch

/**
 * Picks an app to back up, replacing the pane: a header that scrolls away with the list (Close, Refresh, the filters
 * and the search), the running backup or the last result, then one row per app. A asks to back it up, B goes back,
 * L2/R2 jump 20 rows. With a bottom screen the focused app's details are there; without one, each row gets a second
 * line.
 */
@Composable
fun AppBackupsPane(
    state: AppBackupsUiState,
    scriptName: String,
    onIntent: (AppBackupsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = ThorSmTheme.spacing
    val twoLines = !LocalDetailsOnBottomScreen.current
    val entry = rememberListEntryFocus()
    BackHandler { onIntent(AppBackupsIntent.Back) }
    DisposableEffect(Unit) {
        onIntent(AppBackupsIntent.PaneShown(true))
        onDispose { onIntent(AppBackupsIntent.PaneShown(false)) }
    }
    // Focus starts on Close, and moves to the first app once there is one, unless the user moved on.
    ListEntryFocusEffect(entry, hasRows = state.visible.isNotEmpty(), logTag = TAG)
    Column(
        modifier
            .fillMaxSize()
            .padding(start = spacing.xl, end = spacing.xl, top = spacing.lg, bottom = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        AppsList(state, scriptName, twoLines, onIntent, onLeaveLeft, entry, Modifier.weight(1f).fillMaxWidth())
        GamepadHints(paneHints())
    }
    state.confirm?.let { confirm ->
        AppBackupDialog(
            confirm, scriptName,
            onToggleGameFiles = { onIntent(AppBackupsIntent.ToggleGameFiles) },
            onConfirm = { onIntent(AppBackupsIntent.ConfirmBackup) },
            onDismiss = { onIntent(AppBackupsIntent.CancelBackup) },
        )
    }
}

/** A backs up, B goes back, L2/R2 jump, Y is full screen. */
@Composable
private fun paneHints(): List<GamepadHint> = listOf(
    GamepadHint(stringResource(R.string.glyph_a), stringResource(R.string.hint_back_up)),
    GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_back)),
    GamepadHint(stringResource(R.string.glyph_triggers), stringResource(R.string.hint_jump_apps)),
    GamepadHint(
        stringResource(R.string.glyph_y),
        stringResource(if (LocalFullscreen.current) R.string.hint_exit_fullscreen else R.string.hint_fullscreen),
    ),
)

/** The header, the notes, the backup's status, then the apps. L2/R2 move focus 20 rows. */
@Composable
private fun AppsList(
    state: AppBackupsUiState,
    scriptName: String,
    twoLines: Boolean,
    onIntent: (AppBackupsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    entry: ListEntryFocus,
    modifier: Modifier = Modifier,
) {
    val rows = state.visible
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val requesters = remember(rows) { List(rows.size) { FocusRequester() } }
    var current by remember(rows) { mutableIntStateOf(0) }
    fun jump(forward: Boolean) {
        if (rows.isEmpty()) return
        val target = (current + if (forward) JUMP_ROWS else -JUMP_ROWS).coerceIn(0, rows.lastIndex)
        scope.launch {
            listState.scrollToItem((FIRST_ROW_ITEM + target - JUMP_CONTEXT).coerceAtLeast(0))
            withFrameNanos { }
            requesters[target].requestFocusOrLog(TAG) { "the app picker row $target" }
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.onPreviewKeyEvent { e ->
            val forward = when (e.key) {
                Key.ButtonL2, Key.PageUp -> false
                Key.ButtonR2, Key.PageDown -> true
                else -> return@onPreviewKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown) jump(forward)
            true
        },
        verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs),
    ) {
        item(key = HEADER) { AppsHeader(state, onIntent, entry) }
        item(key = STATUS) {
            Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
                AppBackupStatusCard(state.run, state.runRow?.label, state.startError, onDismiss = { onIntent(AppBackupsIntent.DismissResult) })
                AppsNotes(state, scriptName, onIntent)
            }
        }
        if (state.loading && state.apps.isEmpty()) {
            item(key = LOADING) { GamesLoadingIndicator(Modifier.testTag(AppBackupsTags.LOADING), text = stringResource(R.string.app_backups_loading)) }
        }
        itemsIndexed(rows, key = { _, row -> row.packageName }) { index, row ->
            AppBackupRow(
                row = row,
                twoLines = twoLines,
                onBackUp = { onIntent(AppBackupsIntent.AskBackup(row.packageName)) },
                onFocused = {
                    current = index
                    onIntent(AppBackupsIntent.Focus(row.packageName))
                },
                onLeaveLeft = onLeaveLeft,
                modifier = Modifier
                    .testTag(AppBackupsTags.app(row.packageName))
                    .focusRequester(requesters[index])
                    .then(if (index == 0) Modifier.focusRequester(entry.firstRow) else Modifier),
            )
        }
        // Room under the last row, so its focus ring isn't against the hints.
        item(key = LIST_END) { Spacer(Modifier.height(ThorSmTheme.spacing.xs)) }
    }
}

/**
 * The title, Close and Refresh, then the filters and the search, and the updating bar while the last list is made
 * again. Two rows when there's room; on a narrow pane or at a large font size each group gets a line of its own.
 */
@Composable
private fun AppsHeader(state: AppBackupsUiState, onIntent: (AppBackupsIntent) -> Unit, entry: ListEntryFocus) {
    val spacing = ThorSmTheme.spacing
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val roomy = maxWidth >= spacing.compactHeaderMinWidth && fontScale <= LARGE_FONT_SCALE
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            val title: @Composable (Modifier) -> Unit = { m ->
                SectionHeader(
                    stringResource(R.string.app_backups_title), m, compact = true,
                    subtitle = state.folder?.let { stringResource(R.string.app_backups_subtitle, it) },
                )
            }
            if (roomy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                    title(Modifier.weight(1f))
                    AppsButtons(state, onIntent, entry)
                }
                if (state.apps.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        AppsFilterChips(state, onIntent)
                        AppsSearch(state, onIntent, Modifier.weight(1f).widthIn(min = spacing.searchFieldMin))
                    }
                }
            } else {
                title(Modifier)
                AppsButtons(state, onIntent, entry)
                if (state.apps.isNotEmpty()) {
                    AppsFilterChips(state, onIntent)
                    AppsSearch(state, onIntent, Modifier.fillMaxWidth())
                }
            }
            if (state.loading && state.apps.isNotEmpty()) GamesUpdatingBar()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppsButtons(state: AppBackupsUiState, onIntent: (AppBackupsIntent) -> Unit, entry: ListEntryFocus) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        ThorButton(
            stringResource(R.string.action_close), { onIntent(AppBackupsIntent.Close) },
            entry.waitingModifier.testTag(AppBackupsTags.CLOSE), focusRequester = entry.waiting,
        )
        ThorButton(
            stringResource(R.string.action_refresh), { onIntent(AppBackupsIntent.Refresh) }, Modifier.testTag(AppBackupsTags.REFRESH),
            enabled = !state.loading && !state.busy,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppsFilterChips(state: AppBackupsUiState, onIntent: (AppBackupsIntent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        AppsFilter.entries.forEach { filter ->
            ChoiceChip(
                label = stringResource(filterLabel(filter), state.count(filter)),
                selected = filter == state.filter,
                onClick = { onIntent(AppBackupsIntent.Filter(filter)) },
                modifier = Modifier.testTag(AppBackupsTags.filter(filter)),
            )
        }
    }
}

private fun filterLabel(filter: AppsFilter): Int = when (filter) {
    AppsFilter.ALL -> R.string.app_backups_filter_all
    AppsFilter.BACKED_UP -> R.string.app_backups_filter_backed_up
    AppsFilter.NOT_BACKED_UP -> R.string.app_backups_filter_not_backed_up
}

/** The search, without its label drawn (TalkBack still reads it), so it sits beside the filters. */
@Composable
private fun AppsSearch(state: AppBackupsUiState, onIntent: (AppBackupsIntent) -> Unit, modifier: Modifier = Modifier) {
    ThorTextField(
        value = state.query,
        onValueChange = { onIntent(AppBackupsIntent.Search(it)) },
        label = stringResource(R.string.app_backups_search),
        placeholder = stringResource(R.string.app_backups_search_placeholder),
        showLabel = false,
        modifier = modifier.testTag(AppBackupsTags.SEARCH),
    )
}

/** Why the list couldn't be made, why it's empty, the private-data note, and Try again where it could help. */
@Composable
private fun AppsNotes(state: AppBackupsUiState, scriptName: String, onIntent: (AppBackupsIntent) -> Unit) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        Text(stringResource(R.string.app_backups_private_note), style = body, color = colors.warning)
        state.error?.let { Text(it.resolve(), style = body, color = colors.danger, modifier = announced) }
        if (state.supported == false) {
            Text(stringResource(R.string.app_backups_needs_update, scriptName), style = body, color = colors.textSecondary)
        }
        val empty = when {
            state.loading || state.supported != true -> null
            !state.listed -> R.string.app_backups_no_list
            state.apps.isEmpty() -> R.string.app_backups_empty
            state.visible.isEmpty() -> R.string.app_backups_no_match
            else -> null
        }
        empty?.let { Text(stringResource(it), style = body, color = colors.textSecondary) }
        if (!state.loading && state.error != null) {
            ThorButton(stringResource(R.string.action_try_again), { onIntent(AppBackupsIntent.Refresh) }, Modifier.testTag(AppBackupsTags.TRY_AGAIN))
        }
    }
}

private const val TAG = "AppBackupsPane"
private const val JUMP_ROWS = 20

/** Rows kept above the target after a jump, so it doesn't land on the very top edge. */
private const val JUMP_CONTEXT = 3

/** The first app's place in the list: after the header and the status. */
private const val FIRST_ROW_ITEM = 2

// List keys of the items that aren't apps; packages never hold a NUL, so they can't clash.
private const val HEADER = "\u0000header"
private const val STATUS = "\u0000status"
private const val LOADING = "\u0000loading"
private const val LIST_END = "\u0000end"

/** Light and dark at about the size of the Thor's top screen next to the rail. */
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 440)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 440)
private annotation class PanePreviews

@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 440, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 440, fontScale = 2f)
private annotation class PaneLargeFontPreviews

@PanePreviews
@Composable
private fun AppBackupsPanePreview() {
    PreviewSurface { AppBackupsPane(PreviewAppBackups.state(), "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}

@PanePreviews
@Composable
private fun AppBackupsPaneRunningPreview() {
    PreviewSurface { AppBackupsPane(PreviewAppBackups.state().copy(run = PreviewAppBackups.running), "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}

@PanePreviews
@Composable
private fun AppBackupsPaneLoadingPreview() {
    PreviewSurface {
        AppBackupsPane(AppBackupsUiState(available = true, folder = "v0.1.8", supported = true, open = true, loading = true), "SaveScript", onIntent = {}, onLeaveLeft = {})
    }
}

@PaneLargeFontPreviews
@Composable
private fun AppBackupsPaneLargeFontPreview() {
    PreviewSurface { AppBackupsPane(PreviewAppBackups.state(), "SaveScript", onIntent = {}, onLeaveLeft = {}) }
}
