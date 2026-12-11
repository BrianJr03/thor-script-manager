package jr.brian.thorsm.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorTextField
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The games picker's header, which scrolls away with the list: the emulator and what it backs up (with "Updating the
 * list…" beside it), Save, Cancel and one Tick or Untick shown button, then the filters and the search. Two rows when
 * there's room; on a narrow pane or at a large font size each group gets a line of its own.
 */
@Composable
fun GamesPickerHeader(
    view: GamesPickerView,
    onIntent: (ToolsIntent) -> Unit,
    saveButton: FocusRequester,
    entry: ListEntryFocus,
    modifier: Modifier = Modifier,
) {
    val spacing = ThorSmTheme.spacing
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val roomy = maxWidth >= spacing.compactHeaderMinWidth && fontScale <= LARGE_FONT_SCALE
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            if (roomy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                    GamesTitle(view, Modifier.weight(1f))
                    GamesButtons(view, onIntent, saveButton, entry)
                }
                if (view.total > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        GamesFilterChips(view, onIntent)
                        if (view.showSearch) GamesSearch(view, onIntent, Modifier.weight(1f).widthIn(min = spacing.searchFieldMin))
                    }
                }
            } else {
                GamesTitle(view)
                GamesButtons(view, onIntent, saveButton, entry)
                if (view.total > 0) GamesFilterChips(view, onIntent)
                if (view.showSearch) GamesSearch(view, onIntent, Modifier.fillMaxWidth())
            }
        }
    }
}

/** The emulator's icon and name, how many games are ticked and how big they are, and whether the list is being made. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamesTitle(view: GamesPickerView, modifier: Modifier = Modifier) {
    val spacing = ThorSmTheme.spacing
    val status = ThorSmTheme.type.body
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        EmulatorIcon(view.emulator)
        Column {
            SectionHeader(emulatorName(view.emulator), compact = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    stringResource(R.string.games_subtitle, view.selectedCount, view.total, formatBytes(view.selectedBytes)),
                    style = status,
                    color = ThorSmTheme.colors.textSecondary,
                    maxLines = 1,
                )
                loadingText(view)?.let { Text(it, style = status, color = ThorSmTheme.colors.accent, maxLines = 1) }
            }
        }
    }
}

/** "Updating the list…" while the last list shows, "Reading the games…" before there is one; null when idle. */
@Composable
private fun loadingText(view: GamesPickerView): String? = when {
    !view.games.loading -> null
    view.games.rows.isNotEmpty() -> stringResource(R.string.games_refreshing)
    else -> stringResource(R.string.games_loading)
}

/** Save, Cancel, and Tick shown (or Untick shown, once every shown game is ticked). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamesButtons(view: GamesPickerView, onIntent: (ToolsIntent) -> Unit, saveButton: FocusRequester, entry: ListEntryFocus) {
    val tick = !view.allShownTicked
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        ThorButton(
            stringResource(R.string.action_save), { onIntent(ToolsIntent.SaveGames) }, Modifier.testTag(ToolsTags.GAMES_SAVE),
            kind = ButtonKind.Primary, enabled = view.canSave, focusRequester = saveButton,
        )
        ThorButton(
            stringResource(R.string.action_cancel), { onIntent(ToolsIntent.CancelGames) },
            entry.waitingModifier.testTag(ToolsTags.GAMES_CANCEL), focusRequester = entry.waiting,
        )
        ThorButton(
            stringResource(if (tick) R.string.games_tick_shown else R.string.games_untick_shown),
            { onIntent(ToolsIntent.TickShownGames(tick)) },
            Modifier.testTag(ToolsTags.GAMES_TICK_SHOWN),
            enabled = view.rows.isNotEmpty(),
        )
    }
}

/** The filter chips with their counts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamesFilterChips(view: GamesPickerView, onIntent: (ToolsIntent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        view.filters.forEach { filter ->
            ChoiceChip(
                label = stringResource(filterLabel(filter), view.count(filter)),
                selected = filter == view.filter,
                onClick = { onIntent(ToolsIntent.FilterGames(filter)) },
                modifier = Modifier.testTag(ToolsTags.gamesFilter(filter)),
            )
        }
    }
}

private fun filterLabel(filter: GamesFilter): Int = when (filter) {
    GamesFilter.ALL -> R.string.games_filter_all
    GamesFilter.TICKED -> R.string.games_filter_ticked
    GamesFilter.UNTICKED -> R.string.games_filter_unticked
    GamesFilter.NEW -> R.string.games_filter_new
}

/** The search, without its label drawn (TalkBack still reads it), so it sits beside the filters. */
@Composable
private fun GamesSearch(view: GamesPickerView, onIntent: (ToolsIntent) -> Unit, modifier: Modifier = Modifier) {
    ThorTextField(
        value = view.picker.query,
        onValueChange = { onIntent(ToolsIntent.SearchGames(it)) },
        label = stringResource(R.string.games_search),
        placeholder = stringResource(R.string.games_search_placeholder),
        showLabel = false,
        modifier = modifier,
    )
}

/** Whether [GamesNotes] has anything to say; it then gets a place in the list. */
fun hasNotes(view: GamesPickerView, showUnchosen: Boolean): Boolean {
    val games = view.games
    return games.error != null ||
        (showUnchosen && unchosen(view)) ||
        (view.total > 0 && view.selectedCount == 0) ||
        (!games.loading && view.empty != null)
}

private fun unchosen(view: GamesPickerView): Boolean =
    view.games.listed && view.games.noChoiceYet && view.games.scan != EmulatorScan.NOT_INSTALLED

/**
 * Under the header: an error, the gold note that nothing is backed up before a first choice ([showUnchosen]: only
 * without a bottom screen, which says it there), why Save is off, why the list is empty, and Try again where making
 * the list again could help.
 */
@Composable
fun GamesNotes(view: GamesPickerView, showUnchosen: Boolean, onIntent: (ToolsIntent) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    val games = view.games
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        games.error?.let { Text(it.resolve(), style = body, color = colors.danger, modifier = announced) }
        if (showUnchosen && unchosen(view)) {
            Text(stringResource(R.string.games_unchosen_note, emulatorName(view.emulator)), style = ThorSmTheme.type.subtitle, color = colors.warning)
        }
        if (view.total > 0 && view.selectedCount == 0) {
            Text(stringResource(R.string.games_pick_one), style = body, color = colors.warning, modifier = announced)
        }
        val empty = view.empty.takeIf { !games.loading }
        empty?.let { emptyText(it, view)?.let { text -> Text(text.resolve(), style = body, color = colors.textSecondary) } }
        val retry = !games.loading && (games.error != null || empty == GamesEmpty.NO_LIST || empty == GamesEmpty.NO_FOLDER || empty == GamesEmpty.NO_CONTAINERS)
        if (retry) ThorButton(stringResource(R.string.action_try_again), { onIntent(ToolsIntent.RefreshGames) }, Modifier.testTag(ToolsTags.GAMES_TRY_AGAIN))
    }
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
        GamesEmpty.NO_CONTAINERS -> UiText.Res(R.string.games_no_containers, listOf(name))
        GamesEmpty.NO_MATCH -> UiText.Res(R.string.games_no_match)
    }
}

/** From this font scale on, the header's groups each get a line of their own. */
private const val LARGE_FONT_SCALE = 1.3f
