package jr.brian.thorsm.ui.tools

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorTextField
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlinx.coroutines.launch

/**
 * Picks which of one emulator's games SaveScript backs up, replacing the pane. The header says how much is backed up.
 * Save writes the games line, Cancel drops the ticks, and B goes back keeping them for the next time it opens. Start
 * goes to Save and L2/R2 jump 20 rows. With a bottom screen the focused game's details are there; without one, each
 * row gets a second line.
 */
@Composable
fun GamesPickerPane(view: GamesPickerView, onIntent: (ToolsIntent) -> Unit, onLeaveLeft: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = ThorSmTheme.spacing
    val twoLines = !LocalDetailsOnBottomScreen.current
    val saveButton = remember { FocusRequester() }
    val cancelButton = remember { FocusRequester() }
    val firstRow = remember { FocusRequester() }
    var onRows by remember { mutableStateOf(false) }
    val hasRows = view.rows.isNotEmpty()
    BackHandler { onIntent(ToolsIntent.BackGames) }
    DisposableEffect(Unit) {
        onIntent(ToolsIntent.GamesPickerShown(true))
        onDispose { onIntent(ToolsIntent.GamesPickerShown(false)) }
    }
    // Focus starts on Cancel, and moves to the first game once there is one. The last list shows while it refreshes.
    LaunchedEffect(hasRows) {
        if (onRows) return@LaunchedEffect
        runCatching { (if (hasRows) firstRow else cancelButton).requestFocus() }
        onRows = hasRows
    }
    val startToSave = Modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.ButtonStart) return@onPreviewKeyEvent false
        // Save can't take focus while nothing is ticked.
        if (e.type == KeyEventType.KeyDown) runCatching { (if (view.canSave) saveButton else cancelButton).requestFocus() }
        true
    }
    Column(
        modifier.fillMaxSize().then(startToSave).padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        GamesHeader(view)
        GamesActions(view, onIntent, onLeaveLeft, saveButton, cancelButton)
        if (view.total > 0) GamesFilters(view, onIntent, onLeaveLeft)
        GamesNotes(view, onIntent, onLeaveLeft)
        if (hasRows) {
            GamesList(view, twoLines, onIntent, onLeaveLeft, firstRow, Modifier.weight(1f).fillMaxWidth())
        } else {
            Spacer(Modifier.weight(1f))
        }
        GamepadHints(
            sectionHints(
                GamepadHint(stringResource(R.string.glyph_start), stringResource(R.string.hint_to_save)),
                GamepadHint(stringResource(R.string.glyph_triggers), stringResource(R.string.hint_jump_rows)),
            ),
        )
    }
}

/** Left on the first control of a row goes back to the rail, as it does everywhere in a pane. */
private fun Modifier.leaveLeft(onLeaveLeft: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown) {
        onLeaveLeft()
        true
    } else {
        false
    }
}

/** The emulator's icon and name, and how many games are ticked and how big they are. */
@Composable
private fun GamesHeader(view: GamesPickerView) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        EmulatorIcon(view.emulator)
        SectionHeader(
            emulatorName(view.emulator),
            subtitle = stringResource(R.string.games_subtitle, view.selectedCount, view.total, formatBytes(view.selectedBytes)),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamesActions(
    view: GamesPickerView,
    onIntent: (ToolsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    saveButton: FocusRequester,
    cancelButton: FocusRequester,
) {
    val spacing = ThorSmTheme.spacing
    val hasRows = view.rows.isNotEmpty()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        ThorButton(
            stringResource(R.string.action_save), { onIntent(ToolsIntent.SaveGames) }, Modifier.leaveLeft(onLeaveLeft),
            kind = ButtonKind.Primary, enabled = view.canSave, focusRequester = saveButton,
        )
        ThorButton(stringResource(R.string.action_cancel), { onIntent(ToolsIntent.CancelGames) }, focusRequester = cancelButton)
        ThorButton(stringResource(R.string.games_tick_shown), { onIntent(ToolsIntent.TickShownGames(true)) }, enabled = hasRows)
        ThorButton(stringResource(R.string.games_untick_shown), { onIntent(ToolsIntent.TickShownGames(false)) }, enabled = hasRows)
    }
}

/** The filter chips with their counts, and the search once there are enough games to need it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamesFilters(view: GamesPickerView, onIntent: (ToolsIntent) -> Unit, onLeaveLeft: () -> Unit) {
    val spacing = ThorSmTheme.spacing
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        view.filters.forEachIndexed { index, filter ->
            ChoiceChip(
                label = stringResource(filterLabel(filter), view.count(filter)),
                selected = filter == view.filter,
                onClick = { onIntent(ToolsIntent.FilterGames(filter)) },
                modifier = if (index == 0) Modifier.leaveLeft(onLeaveLeft) else Modifier,
            )
        }
    }
    if (view.showSearch) {
        ThorTextField(
            value = view.picker.query,
            onValueChange = { onIntent(ToolsIntent.SearchGames(it)) },
            label = stringResource(R.string.games_search),
            placeholder = stringResource(R.string.games_search_placeholder),
            modifier = Modifier.leaveLeft(onLeaveLeft).fillMaxWidth(),
        )
    }
}

private fun filterLabel(filter: GamesFilter): Int = when (filter) {
    GamesFilter.ALL -> R.string.games_filter_all
    GamesFilter.TICKED -> R.string.games_filter_ticked
    GamesFilter.UNTICKED -> R.string.games_filter_unticked
    GamesFilter.NEW -> R.string.games_filter_new
}

/**
 * Under the buttons: an error, loading, the gold note that nothing is backed up before a first choice, why Save is
 * off, why the list is empty, and Try again where making the list again could help.
 */
@Composable
private fun GamesNotes(view: GamesPickerView, onIntent: (ToolsIntent) -> Unit, onLeaveLeft: () -> Unit) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    val games = view.games
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    games.error?.let { Text(it.resolve(), style = body, color = colors.danger, modifier = announced) }
    when {
        games.loading && games.rows.isNotEmpty() -> Text(stringResource(R.string.games_refreshing), style = body, color = colors.textSecondary)
        games.loading -> Text(stringResource(R.string.games_loading), style = body, color = colors.textSecondary)
    }
    if (games.listed && games.noChoiceYet && games.scan != EmulatorScan.NOT_INSTALLED) {
        Text(stringResource(R.string.games_unchosen_note, emulatorName(view.emulator)), style = ThorSmTheme.type.subtitle, color = colors.warning)
    }
    if (view.total > 0 && view.selectedCount == 0) {
        Text(stringResource(R.string.games_pick_one), style = body, color = colors.warning, modifier = announced)
    }
    val empty = view.empty.takeIf { !games.loading }
    empty?.let { emptyText(it, view)?.let { text -> Text(text.resolve(), style = body, color = colors.textSecondary) } }
    val retry = !games.loading && (games.error != null || empty == GamesEmpty.NO_LIST || empty == GamesEmpty.NO_FOLDER)
    if (retry) ThorButton(stringResource(R.string.games_try_again), { onIntent(ToolsIntent.RefreshGames) }, Modifier.leaveLeft(onLeaveLeft))
}

/** Why the list is empty, in the user's words; null when the error above already says it. */
@Composable
private fun emptyText(empty: GamesEmpty, view: GamesPickerView): UiText? {
    val name = emulatorName(view.emulator)
    return when (empty) {
        GamesEmpty.NO_LIST -> UiText.Res(R.string.games_no_list).takeIf { view.games.error == null }
        GamesEmpty.NOT_INSTALLED -> UiText.Res(R.string.games_not_installed, listOf(name))
        GamesEmpty.NO_FOLDER -> UiText.Res(R.string.games_no_folder, listOf(name))
        GamesEmpty.DISABLED -> UiText.Res(R.string.games_disabled, listOf(name))
        GamesEmpty.NO_SAVES -> UiText.Res(R.string.games_no_saves)
        GamesEmpty.NO_MATCH -> UiText.Res(R.string.games_no_match)
    }
}

/** The games, one focusable row each. L2/R2 move focus 20 rows. */
@Composable
private fun GamesList(
    view: GamesPickerView,
    twoLines: Boolean,
    onIntent: (ToolsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    firstRow: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val rows = view.rows
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val requesters = remember(rows) { List(rows.size) { FocusRequester() } }
    var current by remember(rows) { mutableIntStateOf(0) }
    fun jump(by: Int) {
        val target = (current + by).coerceIn(0, rows.lastIndex)
        scope.launch {
            listState.scrollToItem((target - JUMP_CONTEXT).coerceAtLeast(0))
            withFrameNanos { }
            runCatching { requesters[target].requestFocus() }
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.onPreviewKeyEvent { e ->
            val by = when (e.key) {
                Key.ButtonL2, Key.PageUp -> -JUMP_ROWS
                Key.ButtonR2, Key.PageDown -> JUMP_ROWS
                else -> return@onPreviewKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown) jump(by)
            true
        },
        verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs),
    ) {
        itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
            GameRowItem(
                row = row,
                ticked = row.key in view.selection,
                showNew = view.showNew,
                twoLines = twoLines,
                onToggle = { onIntent(ToolsIntent.ToggleGame(row.key)) },
                onFocused = {
                    current = index
                    onIntent(ToolsIntent.FocusGame(row.key))
                },
                onLeaveLeft = onLeaveLeft,
                modifier = Modifier
                    .focusRequester(requesters[index])
                    .then(if (index == 0) Modifier.focusRequester(firstRow) else Modifier),
            )
        }
        // Room under the last row, so its focus ring isn't against the hints.
        item(key = LIST_END) { Spacer(Modifier.height(ThorSmTheme.spacing.xs)) }
    }
}

private const val JUMP_ROWS = 20

/** Rows kept above the target after a jump, so it doesn't land on the very top edge. */
private const val JUMP_CONTEXT = 3
private const val LIST_END = "\u0000end"

@ThemePreviews
@Composable
private fun GamesPickerPanePreview() {
    PreviewSurface {
        GamesPickerPane(
            GamesPickerView(GamesPicker(PreviewGames.emulator), PreviewGames.state),
            onIntent = {},
            onLeaveLeft = {},
        )
    }
}

@ThemePreviews
@Composable
private fun GamesPickerPaneUnchosenPreview() {
    PreviewSurface {
        val games = PreviewGames.state.copy(noChoiceYet = true, rows = PreviewGames.rows.map { it.copy(ticked = false) })
        GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), games), onIntent = {}, onLeaveLeft = {})
    }
}

@ThemePreviews
@Composable
private fun GamesPickerPaneNoFolderPreview() {
    PreviewSurface {
        val games = GamesState("melonds", listed = true, scan = EmulatorScan.NO_FOLDER)
        GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), games), onIntent = {}, onLeaveLeft = {})
    }
}
