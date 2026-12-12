package jr.brian.thorsm.ui.tools

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.R
import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.LocalFullscreen
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlinx.coroutines.launch

/**
 * Picks which of one emulator's games SaveScript backs up, replacing the pane. A compact header ([GamesPickerHeader])
 * scrolls away with the games, so the list gets the room. Save writes the games line, Cancel drops the ticks, and B goes
 * back keeping them for the next time it opens. Start goes to Save and L2/R2 jump 20 rows, or between container headers. With a bottom screen the
 * focused game's details and the gold note are there; without one, each row gets a second line and the note shows here.
 */
@Composable
fun GamesPickerPane(view: GamesPickerView, onIntent: (ToolsIntent) -> Unit, onLeaveLeft: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = ThorSmTheme.spacing
    val detailsBelow = LocalDetailsOnBottomScreen.current
    val saveButton = remember { FocusRequester() }
    val entry = rememberListEntryFocus()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    BackHandler { onIntent(ToolsIntent.BackGames) }
    DisposableEffect(Unit) {
        onIntent(ToolsIntent.GamesPickerShown(true))
        onDispose { onIntent(ToolsIntent.GamesPickerShown(false)) }
    }
    // Focus starts on Cancel, and moves to the first game once there is one, unless the user moved on. The last list
    // shows while it refreshes.
    ListEntryFocusEffect(entry, hasRows = view.rows.isNotEmpty(), logTag = TAG)
    val startToSave = Modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.ButtonStart) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) {
            scope.launch {
                // The header may have scrolled away with the list: bring it back first.
                listState.scrollToItem(0)
                withFrameNanos { }
                // Save can't take focus while nothing is ticked.
                (if (view.canSave) saveButton else entry.waiting).requestFocusOrLog(TAG) {
                    if (view.canSave) "the games picker's Save button" else "the games picker's Close button"
                }
            }
        }
        true
    }
    // Left moves to the control beside it; with none (the first of a line, a game), back to the rail.
    val leftToRail = Modifier.onKeyEvent { e ->
        if (e.key != Key.DirectionLeft) return@onKeyEvent false
        if (e.type == KeyEventType.KeyDown && !focusManager.moveFocus(FocusDirection.Left)) onLeaveLeft()
        true
    }
    Column(
        modifier
            .fillMaxSize()
            .then(startToSave)
            .then(leftToRail)
            .padding(start = spacing.xl, end = spacing.xl, top = spacing.lg, bottom = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        GamesList(
            view = view,
            twoLines = !detailsBelow,
            onIntent = onIntent,
            onLeaveLeft = onLeaveLeft,
            focus = PickerFocus(saveButton, entry),
            listState = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        GamepadHints(pickerHints(view.hasHeaders))
    }
}

/** The controls the pane moves focus to: Save, and Cancel and the first game ([entry]). */
private class PickerFocus(val save: FocusRequester, val entry: ListEntryFocus)

/**
 * Short hints, so they fit on one line: A ticks, B goes back, Start saves, L2/R2 jump (to the next container with
 * [containers]), Y is full screen.
 */
@Composable
private fun pickerHints(containers: Boolean): List<GamepadHint> = listOf(
    GamepadHint(stringResource(R.string.glyph_a), stringResource(R.string.hint_tick)),
    GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_back)),
    GamepadHint(stringResource(R.string.glyph_start), stringResource(R.string.action_save)),
    GamepadHint(
        stringResource(R.string.glyph_triggers),
        stringResource(if (containers) R.string.hint_jump_containers else R.string.hint_jump_rows),
    ),
    GamepadHint(
        stringResource(R.string.glyph_y),
        stringResource(if (LocalFullscreen.current) R.string.hint_exit_fullscreen else R.string.hint_fullscreen),
    ),
)

/**
 * The header, the notes when there are any, then one focusable row per game, under container headers for a PC
 * emulator with shared containers ([GamesPickerView.items]). L2/R2 move focus to the previous or next container header
 * when there are any, else 20 rows.
 */
@Composable
private fun GamesList(
    view: GamesPickerView,
    twoLines: Boolean,
    onIntent: (ToolsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    focus: PickerFocus,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val items = view.items
    val scope = rememberCoroutineScope()
    val requesters = remember(items) { List(items.size) { FocusRequester() } }
    var current by remember(items) { mutableIntStateOf(0) }
    // The gold note is on the bottom screen when there is one.
    val notes = hasNotes(view, showUnchosen = twoLines)
    val firstRowItem = if (notes) 2 else 1
    fun jump(forward: Boolean) {
        if (items.isEmpty()) return
        val target = jumpTarget(items, current, forward)
        scope.launch {
            listState.scrollToItem((firstRowItem + target - JUMP_CONTEXT).coerceAtLeast(0))
            withFrameNanos { }
            requesters[target].requestFocusOrLog(TAG) { "the games picker item $target" }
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
        item(key = HEADER) { GamesPickerHeader(view, onIntent, focus.save, focus.entry) }
        if (notes) item(key = NOTES) { GamesNotes(view, showUnchosen = twoLines, onIntent = onIntent) }
        if (view.progress == GamesProgress.LOADING) item(key = LOADING) { GamesLoadingIndicator() }
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            val itemFocus = Modifier
                .focusRequester(requesters[index])
                .then(if (index == 0) Modifier.focusRequester(focus.entry.firstRow) else Modifier)
            when (item) {
                is PickerItem.Header -> ContainerHeader(
                    label = containerHeaderLabel(item.group),
                    gameCount = item.group.keys.size,
                    tickedCount = view.tickedCount(item.group),
                    onToggle = { onIntent(ToolsIntent.ToggleContainer(item.group.keys)) },
                    onFocused = { current = index },
                    onLeaveLeft = onLeaveLeft,
                    modifier = Modifier.testTag(ToolsTags.container(item.group.id)).then(itemFocus),
                )
                is PickerItem.Game -> GameRowItem(
                    row = item.row,
                    ticked = item.row.key in view.selection,
                    showNew = view.showNew,
                    twoLines = twoLines,
                    onToggle = { onIntent(ToolsIntent.ToggleGame(item.row.key)) },
                    onFocused = {
                        current = index
                        onIntent(ToolsIntent.FocusGame(item.row.key))
                    },
                    onLeaveLeft = onLeaveLeft,
                    modifier = Modifier.testTag(ToolsTags.game(item.row.key)).then(itemFocus),
                )
            }
        }
        // Room under the last row, so its focus ring isn't against the hints.
        item(key = LIST_END) { Spacer(Modifier.height(ThorSmTheme.spacing.xs)) }
    }
}

/**
 * Where L2 ([forward] false) or R2 moves focus from item [current]: the previous or next container header when the
 * list has any (the first item before the first header, the last item after the last one), else 20 rows.
 */
fun jumpTarget(items: List<PickerItem>, current: Int, forward: Boolean): Int {
    val headers = items.indices.filter { items[it] is PickerItem.Header }
    if (headers.isEmpty()) return (current + if (forward) JUMP_ROWS else -JUMP_ROWS).coerceIn(0, items.lastIndex)
    return if (forward) headers.firstOrNull { it > current } ?: items.lastIndex else headers.lastOrNull { it < current } ?: 0
}

private const val JUMP_ROWS = 20

private const val TAG = "GamesPicker"

/** Rows kept above the target after a jump, so it doesn't land on the very top edge. */
private const val JUMP_CONTEXT = 3

// List keys of the items that aren't games; game keys never hold a NUL, so they can't clash.
private const val HEADER = "\u0000header"
private const val NOTES = "\u0000notes"
private const val LOADING = "\u0000loading"
private const val LIST_END = "\u0000end"

/** Light and dark at about the size of the Thor's top screen next to the rail. */
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 440)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 440)
private annotation class PickerPreviews

@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 440, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 440, fontScale = 2f)
private annotation class PickerLargeFontPreviews

private val previewRows = PreviewGames.rows + PreviewGames.rows.mapIndexed { i, row -> row.copy(key = "${row.key}-$i", new = false) }

@PickerPreviews
@Composable
private fun GamesPickerPanePreview() {
    PreviewSurface {
        GamesPickerPane(
            GamesPickerView(GamesPicker(PreviewGames.emulator), PreviewGames.state.copy(rows = previewRows, loading = true)),
            onIntent = {},
            onLeaveLeft = {},
        )
    }
}

@PickerPreviews
@Composable
private fun GamesPickerPaneFirstLoadPreview() {
    PreviewSurface {
        val games = GamesState(PreviewGames.emulator.id, loading = true)
        GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), games), onIntent = {}, onLeaveLeft = {})
    }
}

@PickerPreviews
@Composable
private fun GamesPickerPaneUnchosenPreview() {
    PreviewSurface {
        val games = PreviewGames.state.copy(noChoiceYet = true, rows = previewRows.map { it.copy(ticked = false) })
        GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), games), onIntent = {}, onLeaveLeft = {})
    }
}

@PickerLargeFontPreviews
@Composable
private fun GamesPickerPaneLargeFontPreview() {
    PreviewSurface {
        GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), PreviewGames.state.copy(rows = previewRows)), onIntent = {}, onLeaveLeft = {})
    }
}

@PickerPreviews
@Composable
private fun GamesPickerPanePcContainersPreview() {
    PreviewSurface {
        GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.pcEmulator), PreviewGames.pcState), onIntent = {}, onLeaveLeft = {})
    }
}

@PickerPreviews
@Composable
private fun GamesPickerPaneGameNativePreview() {
    PreviewSurface {
        GamesPickerPane(
            GamesPickerView(GamesPicker(PreviewGames.gameNativeEmulator), PreviewGames.gameNativeState),
            onIntent = {},
            onLeaveLeft = {},
        )
    }
}

@PickerPreviews
@Composable
private fun GamesPickerPaneNoContainersPreview() {
    PreviewSurface {
        val games = GamesState("gamehub_lite", pc = true, listed = true, scan = EmulatorScan.SCANNED)
        GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.pcEmulator), games), onIntent = {}, onLeaveLeft = {})
    }
}

@PickerPreviews
@Composable
private fun GamesPickerPaneNoFolderPreview() {
    PreviewSurface {
        val games = GamesState("melonds", listed = true, scan = EmulatorScan.NO_FOLDER)
        GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), games), onIntent = {}, onLeaveLeft = {})
    }
}
