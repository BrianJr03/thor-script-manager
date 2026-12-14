package jr.brian.thorsm.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.R
import jr.brian.thorsm.data.games.GameKind
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.theme.BottomScreenPreviews
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** True when the bottom screen shows the focused game's details, so the picker's rows keep to one line. */
val LocalDetailsOnBottomScreen = staticCompositionLocalOf { false }

/** What the bottom screen shows while a games picker is open on the top screen. */
data class GamesPanelState(
    val emulator: WatchedEmulator,
    val focused: GameRow?,
    /** The focused game is ticked in the picker (saved or not). */
    val focusedTicked: Boolean,
    /** SaveScript lists games but this emulator has no choice yet, so nothing of it is backed up. */
    val unchosen: Boolean,
    /** New games that the saved choice leaves out. */
    val newUnticked: Int,
    val showNew: Boolean,
)

/** A request from the bottom screen to open [emulator]'s games picker for script [profileId] on the top screen. */
data class GamesOpen(val profileId: String, val emulator: String)

/**
 * The games choice between the two screens: the open picker's focused game for the bottom screen ([panel], null while
 * no picker is on screen), and the bottom screen's request to open a picker on the top screen ([open]).
 */
@Singleton
class GamesFocusStore @Inject constructor() {
    private val _panel = MutableStateFlow<GamesPanelState?>(null)
    val panel: StateFlow<GamesPanelState?> = _panel.asStateFlow()

    private val _open = MutableStateFlow<GamesOpen?>(null)

    /** A picker to open on the top screen, until the screen for its script takes it. */
    val open: StateFlow<GamesOpen?> = _open.asStateFlow()

    fun show(panel: GamesPanelState?) {
        _panel.value = panel
    }

    fun requestOpen(request: GamesOpen) {
        _open.value = request
    }

    /** True for the one caller that takes [request] while it's still the one waiting, which then opens it. */
    fun take(request: GamesOpen): Boolean = _open.compareAndSet(request, null)
}

/** The bottom screen's view of [GamesFocusStore]. */
@HiltViewModel
class GamesPanelViewModel @Inject constructor(store: GamesFocusStore) : ViewModel() {
    val panel: StateFlow<GamesPanelState?> = store.panel
}

/**
 * Bottom screen while a games picker is open: a long run's progress card ([progress]), what isn't backed up, then the
 * focused game's details.
 */
@Composable
fun GamesPanel(state: GamesPanelState, modifier: Modifier = Modifier, progress: @Composable (Modifier) -> Unit = {}) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        progress(Modifier.fillMaxWidth().widthIn(max = spacing.explanationWidth))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            EmulatorIcon(state.emulator)
            Text(
                stringResource(R.string.games_panel_title, state.emulator.name),
                style = ThorSmTheme.type.subtitle,
                color = colors.textPrimary,
            )
        }
        GamesPanelNotes(state)
        val focused = state.focused
        if (focused == null) {
            Text(stringResource(R.string.games_panel_empty), style = ThorSmTheme.type.body, color = colors.textSecondary)
        } else {
            GameDetails(
                focused, state.focusedTicked, state.showNew,
                Modifier.fillMaxWidth().widthIn(max = spacing.explanationWidth),
            )
        }
    }
}

/** The gold notes: nothing backed up before a first choice, and new games left out. */
@Composable
private fun GamesPanelNotes(state: GamesPanelState) {
    val warning = ThorSmTheme.colors.warning
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    if (state.unchosen) {
        Text(
            stringResource(R.string.games_unchosen_note, state.emulator.name),
            style = ThorSmTheme.type.subtitle,
            color = warning,
            modifier = announced,
        )
    }
    if (state.showNew && state.newUnticked > 0) {
        Text(
            pluralStringResource(R.plurals.games_new_not_backed_up, state.newUnticked, state.newUnticked),
            style = ThorSmTheme.type.body,
            color = warning,
            modifier = announced,
        )
    }
}

/** One game's details: what it is, how big, when it was played, whether it's ticked, and where it is. */
@Composable
fun GameDetails(row: GameRow, ticked: Boolean, showNew: Boolean, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val mono = ThorSmTheme.type.mono
    InfoCard(modifier) {
        Text(gameTitle(row), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        GamePills(row, showNew)
        InfoRow(stringResource(R.string.games_detail_key), row.key, valueStyle = mono)
        InfoRow(stringResource(R.string.games_detail_kind), stringResource(kindLabel(row.kind)))
        containerText(row)?.let { InfoRow(stringResource(R.string.games_detail_container), it) }
        if (!row.gone) InfoRow(stringResource(R.string.games_detail_size), formatBytes(row.bytes))
        playedDate(row)?.let { InfoRow(stringResource(R.string.games_detail_played), it) }
        InfoRow(
            stringResource(R.string.games_detail_choice),
            stringResource(if (ticked) R.string.games_ticked else R.string.games_unticked),
            valueColor = if (ticked) colors.ram else colors.textSecondary,
        )
        if (row.path.isNotEmpty()) {
            InfoRow(stringResource(R.string.games_detail_where), row.path, valueStyle = mono, valueColor = colors.textSecondary)
        }
    }
}

/** The New, Whole card, Guessed and Gone pills a row carries, if any. */
@Composable
fun GamePills(row: GameRow, showNew: Boolean, modifier: Modifier = Modifier) {
    val newPill = showNew && row.new
    val cardPill = row.kind == GameKind.CARD
    if (!newPill && !cardPill && !row.guessed && !row.gone) return
    val colors = ThorSmTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        if (newPill) StatusPill(stringResource(R.string.games_new), colors.warning)
        if (cardPill) StatusPill(stringResource(R.string.games_whole_card), colors.textSecondary)
        if (row.guessed) StatusPill(stringResource(R.string.games_guessed), colors.textSecondary)
        if (row.gone) StatusPill(stringResource(R.string.games_gone), colors.danger)
    }
}

private fun kindLabel(kind: GameKind): Int = when (kind) {
    GameKind.SAVE -> R.string.games_kind_save
    GameKind.STATE -> R.string.games_kind_state
    GameKind.SHARED -> R.string.games_shared
    GameKind.CARD -> R.string.games_kind_card
    GameKind.PC -> R.string.games_kind_pc
}

@BottomScreenPreviews
@Composable
private fun GamesPanelPreview() {
    PreviewSurface {
        GamesPanel(
            GamesPanelState(
                emulator = PreviewData.emulators[2],
                focused = PreviewGames.rows.first(),
                focusedTicked = true,
                unchosen = false,
                newUnticked = 2,
                showNew = true,
            ),
        )
    }
}

@BottomScreenPreviews
@Composable
private fun GamesPanelUnchosenPreview() {
    PreviewSurface {
        GamesPanel(
            GamesPanelState(
                emulator = PreviewData.emulators[2],
                focused = null,
                focusedTicked = false,
                unchosen = true,
                newUnticked = 0,
                showNew = false,
            ),
        )
    }
}

@ThemePreviews
@Composable
private fun GameDetailsCardPreview() {
    PreviewSurface { GameDetails(PreviewGames.rows.last(), ticked = false, showNew = true) }
}

@ThemePreviews
@Composable
private fun GameDetailsPcPreview() {
    PreviewSurface { GameDetails(PreviewGames.pcRows.first(), ticked = true, showNew = true) }
}
