package jr.brian.thorsm.ui.tools

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.MainActivity
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.ProfileServices
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.profileViewModel
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.TopSection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface GamesNoteIntent {
    /** Opens the note's first emulator's games picker on the top screen. */
    data object Open : GamesNoteIntent
}

/**
 * The bottom screen's games note for one script: the Watched emulators card's warning ([note]), read again whenever
 * its version changes or the games change on either screen. Null without one, and for a script with no games choice.
 */
@HiltViewModel(assistedFactory = GamesNoteViewModel.Factory::class)
class GamesNoteViewModel @AssistedInject constructor(
    @Assisted private val profileId: String,
    repositories: ScriptRepositories,
    private val labels: AppLabels,
    private val gamesFocus: GamesFocusStore,
) : ViewModel() {
    private val services = repositories.get(profileId)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<GamesNote?> = (
        services.games?.let { games ->
            val folders = services.scripts.state.map { it.targetFolder }.distinctUntilChanged()
            combine(folders, games.changes) { folder, _ -> folder }.mapLatest { folder ->
                folder?.let {
                    // A job of its own, so a newer change can't cancel a list half made. Its result comes back as a change.
                    viewModelScope.launch { games.makeListOnce(it) }
                    readGamesNote(services, labels, it)
                }
            }
        } ?: flowOf(null)
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun onIntent(intent: GamesNoteIntent) {
        when (intent) {
            GamesNoteIntent.Open -> state.value?.let { gamesFocus.requestOpen(GamesOpen(profileId, it.emulator)) }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(profileId: String): GamesNoteViewModel
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * The Watched emulators card's warning for [services]' script at [folder] ([GamesOverview.note]), from the same list,
 * choices, seen games and emulators the card uses. Null without one, or when the games can't be read.
 */
suspend fun readGamesNote(services: ProfileServices, labels: AppLabels, folder: String): GamesNote? {
    val games = services.games ?: return null
    return try {
        val snapshot = games.read(folder, named = false)
        GamesOverview(snapshot.states()).note(enabledEmulators(services.folders, labels, folder))
    } catch (e: IOException) {
        AppLog.w(NOTE_TAG, e) { "cannot read the games of $folder" }
        null
    }
}

/**
 * The bottom screen's gold note for script [profileId] when games aren't backed up: A or a tap brings the top screen to
 * Active with the first such emulator's games open. Nothing at all while there's nothing to say.
 */
@Composable
fun GamesNoteRoute(profileId: String, modifier: Modifier = Modifier) {
    val vm = profileViewModel<GamesNoteViewModel, GamesNoteViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
    val note by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    note?.let {
        GamesNoteCard(
            summary = it.summary,
            onOpen = {
                vm.onIntent(GamesNoteIntent.Open)
                openActive(context)
            },
            modifier = modifier,
        )
    }
}

/**
 * Brings the top screen forward on Active, the way a release alert opens Browse, with the games picker taking focus.
 * On the top screen's display: started from the bottom screen's context, it would otherwise move there.
 */
private fun openActive(context: Context) {
    val intent = MainActivity.openSectionIntent(context, TopSection.ACTIVE, gamesPicker = true)
    runCatching { MainActivity.startOnTopScreen(context, intent) }
        .onFailure { AppLog.w(NOTE_TAG, it) { "cannot open Active for the games" } }
}

private const val NOTE_TAG = "GamesNote"

/** The gold note: what isn't backed up, with Choose games under it. Focusable; A or a tap runs [onOpen]. */
@Composable
fun GamesNoteCard(summary: GamesSummary, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val focused = focusState()
    val scale by animateFloatAsState(if (focused.value) motion.focusScale else 1f, motion.quick(), label = "gamesNoteScale")
    val shape = ThorSmTheme.shapes.card
    Row(
        modifier
            .scale(scale)
            .heightIn(min = spacing.touchTarget)
            .clip(shape)
            .background(if (focused.value) colors.surfaceHigh else colors.surface)
            .border(spacing.focusRing, if (focused.value) colors.focusRing else colors.warning, shape)
            .focusControl(focused, onOpen)
            .onTap(onTap = onOpen)
            .padding(horizontal = spacing.lg, vertical = spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        // Decorative: the text says what's wrong.
        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.warning)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(gamesSummaryText(summary), style = ThorSmTheme.type.subtitle, color = colors.warning)
            Text(stringResource(R.string.games_button_choose), style = ThorSmTheme.type.label, color = colors.textSecondary)
        }
    }
}

/** What a [GamesSummary] says, on the Watched emulators card and the bottom screen alike. */
@Composable
fun gamesSummaryText(summary: GamesSummary): String = when (summary) {
    is GamesSummary.Unchosen -> pluralStringResource(R.plurals.games_summary_unchosen, summary.emulators, summary.emulators)
    is GamesSummary.NewNotBackedUp -> pluralStringResource(R.plurals.games_new_not_backed_up, summary.games, summary.games)
    is GamesSummary.BackingUp -> pluralStringResource(R.plurals.games_summary_backing_up, summary.games, summary.games)
}

@ThemePreviews
@Composable
private fun GamesNoteUnchosenPreview() {
    PreviewSurface { GamesNoteCard(GamesSummary.Unchosen(2), onOpen = {}, modifier = Modifier.fillMaxWidth()) }
}

@ThemePreviews
@Composable
private fun GamesNoteNewPreview() {
    PreviewSurface { GamesNoteCard(GamesSummary.NewNotBackedUp(1), onOpen = {}, modifier = Modifier.fillMaxWidth()) }
}
