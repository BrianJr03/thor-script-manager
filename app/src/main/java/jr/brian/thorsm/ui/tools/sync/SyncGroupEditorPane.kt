package jr.brian.thorsm.ui.tools.sync

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.FocusCard
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.focusWhenShown
import jr.brian.thorsm.ui.formatKb
import jr.brian.thorsm.ui.theme.NarrowPanePreviews
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.ListEntryFocus
import jr.brian.thorsm.ui.tools.ListEntryFocusEffect
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.rememberListEntryFocus
import jr.brian.thorsm.ui.top.SectionPane

/**
 * Link a game, in place of Tools: pick a game that has a save in either app, then review which save the first sync
 * copies and Link. With a save in one app it copies that one; with saves in both, the two sit side by side and neither
 * is picked until the user picks one, and one that looks smaller asks Copy it anyway before Link works. B goes back
 * one step, then out; Start links on the review. The game step starts on its first game (on Back while the list
 * loads); the review starts on Link, or on the first Use this save when there are two.
 */
@Composable
fun SyncGroupEditorPane(
    editor: SyncEditor,
    apps: List<WatchedEmulator>,
    onIntent: (SyncIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onIntent(SyncIntent.Back) }
    val startToLink = Modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.ButtonStart || editor.step != SyncStep.REVIEW) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) onIntent(SyncIntent.Link)
        true
    }
    // A fresh pane per step, so each starts at its top with its own first focus.
    key(editor.step) {
        val entry = rememberListEntryFocus()
        val focus = remember { ReviewFocus() }
        val hasRows = when (editor.step) {
            // With no games, the first focus goes to Refresh or Try again under the note.
            SyncStep.GAME -> !editor.loading
            SyncStep.REVIEW -> editor.chosenCandidate != null
        }
        ListEntryFocusEffect(entry, hasRows = hasRows, logTag = TAG)
        if (editor.step == SyncStep.REVIEW) ReviewFocusEffect(editor, focus)
        SectionPane(onLeaveLeft, editorHints(editor.step), modifier.then(startToLink)) {
            EditorHeader(editor, entry, focus, onIntent)
            when (editor.step) {
                SyncStep.GAME -> GameStep(editor, apps, entry, onIntent)
                SyncStep.REVIEW -> editor.chosenCandidate?.let { ReviewStep(editor, it, entry, focus, onIntent) }
            }
        }
    }
}

/** Where the review moves focus once a save is picked: Copy it anyway when it looks smaller, else Link. */
private class ReviewFocus {
    val link = FocusRequester()
    val confirm = FocusRequester()
}

/** After a pick (or Copy it anyway), focus moves on to the next thing to press, so the user isn't left on a stale button. */
@Composable
private fun ReviewFocusEffect(editor: SyncEditor, focus: ReviewFocus) {
    val needsPick = editor.chosenCandidate?.needsPick == true
    val target = when {
        !needsPick || editor.source == null -> null
        editor.looksSmaller && !editor.shrinkConfirmed -> focus.confirm
        else -> focus.link
    }
    val first = remember { mutableStateOf(true) }
    LaunchedEffect(editor.source, editor.shrinkConfirmed) {
        if (first.value) {
            first.value = false
            return@LaunchedEffect
        }
        target?.focusWhenShown(TAG) { "the review's next step" }
    }
}

/** The title, the step, what it asks, and Back (with Link on the review). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorHeader(editor: SyncEditor, entry: ListEntryFocus, focus: ReviewFocus, onIntent: (SyncIntent) -> Unit) {
    val spacing = ThorSmTheme.spacing
    val title = editor.chosenCandidate?.takeIf { editor.step == SyncStep.REVIEW }?.name ?: stringResource(R.string.sync_editor_title)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        SectionHeader(title, subtitle = stringResource(R.string.sync_editor_step, editor.stepNumber, SyncEditor.STEPS))
        if (editor.step == SyncStep.GAME) {
            Text(stringResource(R.string.sync_editor_pick), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ThorButton(
                stringResource(R.string.hint_back), { onIntent(SyncIntent.Back) },
                entry.waitingModifier.testTag(SyncTags.EDITOR_BACK), focusRequester = entry.waiting, enabled = !editor.linking,
            )
            if (editor.step == SyncStep.REVIEW) {
                // With two saves the review's first focus is the first Use this save, not the disabled Link.
                val firstFocus = editor.chosenCandidate?.needsPick != true
                ThorButton(
                    stringResource(if (editor.linking) R.string.sync_editor_linking else R.string.sync_editor_link),
                    { onIntent(SyncIntent.Link) },
                    Modifier.testTag(SyncTags.EDITOR_LINK),
                    kind = ButtonKind.Primary, enabled = editor.canLink,
                    focusRequester = if (firstFocus) entry.firstRow else focus.link,
                )
            }
        }
        editor.error?.let {
            Text(
                it.resolve(), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.danger,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** Loading, Try again after an error, nothing to link yet, or one row per game. */
@Composable
private fun GameStep(editor: SyncEditor, apps: List<WatchedEmulator>, entry: ListEntryFocus, onIntent: (SyncIntent) -> Unit) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    when {
        editor.loading -> Text(stringResource(R.string.sync_editor_loading), style = body, color = colors.textSecondary)
        editor.candidates.isEmpty() -> {
            val first = apps.getOrNull(0)?.let { syncAppName(it) }.orEmpty()
            val second = apps.getOrNull(1)?.let { syncAppName(it) }.orEmpty()
            val note = if (editor.allLinked) stringResource(R.string.sync_editor_all_linked) else stringResource(R.string.sync_editor_empty, first, second)
            Text(note, style = body, color = colors.textSecondary)
            ThorButton(
                stringResource(if (editor.error != null) R.string.action_try_again else R.string.action_refresh), { onIntent(SyncIntent.RetryGames) },
                Modifier.testTag(if (editor.error != null) SyncTags.EDITOR_TRY_AGAIN else SyncTags.EDITOR_REFRESH),
                focusRequester = entry.firstRow,
            )
        }
    }
    editor.candidates.forEachIndexed { index, candidate ->
        key(candidate.key) {
            SyncCandidateRow(
                candidate,
                onPick = { onIntent(SyncIntent.PickGame(candidate.key)) },
                modifier = Modifier
                    .testTag(SyncTags.game(candidate.key))
                    .then(if (index == 0) Modifier.focusRequester(entry.firstRow) else Modifier),
            )
        }
    }
}

/** A game to pick: its name over its key, and which apps have a save of it. */
@Composable
fun SyncCandidateRow(candidate: SyncCandidate, onPick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    FocusCard(onPick, modifier.fillMaxWidth()) {
        Text(candidate.name, style = ThorSmTheme.type.subtitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(candidate.key, style = ThorSmTheme.type.mono, color = colors.textTertiary)
        LinkedAppsStrip(candidate.apps)
        if (candidate.withoutSave.isNotEmpty()) {
            Text(
                stringResource(R.string.sync_editor_only_in, candidate.sides.map { syncAppName(it.emulator) }.joinToString()),
                style = ThorSmTheme.type.caption,
                color = colors.textSecondary,
            )
        }
    }
}

/** What Link does, then each app's save: listed when only one has a save, side by side to pick from when both do. */
@Composable
private fun ReviewStep(editor: SyncEditor, candidate: SyncCandidate, entry: ListEntryFocus, focus: ReviewFocus, onIntent: (SyncIntent) -> Unit) {
    val spacing = ThorSmTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Text(reviewText(candidate, editor.source), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textPrimary)
        if (candidate.needsPick) {
            SourcePicker(editor, candidate, entry, onIntent)
            editor.source?.takeIf { editor.looksSmaller }?.let { from ->
                SyncShrinkWarning(
                    from = syncAppName(candidate.side(from)?.emulator ?: return@let),
                    to = candidate.targets(from).map { syncAppName(it) }.joinToString(),
                    onConfirm = { onIntent(SyncIntent.ConfirmShrink) },
                    confirmed = editor.shrinkConfirmed,
                    enabled = !editor.linking,
                    confirmFocus = focus.confirm,
                )
            }
        } else {
            candidate.apps.forEach { app -> key(app.id) { SyncSideCard(app, candidate) } }
        }
    }
}

/** Both saves side by side, neither picked for the user; Use this save picks one as the first sync's source. */
@Composable
private fun SourcePicker(editor: SyncEditor, candidate: SyncCandidate, entry: ListEntryFocus, onIntent: (SyncIntent) -> Unit) {
    val newest = candidate.newest
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        candidate.sides.forEachIndexed { index, side ->
            val id = side.emulator.id
            val picked = editor.source == id
            key(id) {
                SyncSaveCard(
                    appName = syncAppName(side.emulator),
                    lastPlayed = side.mtime,
                    bytes = side.bytes,
                    action = stringResource(if (picked) R.string.sync_using_save else R.string.sync_use_save),
                    onAction = { onIntent(SyncIntent.PickSource(id)) },
                    modifier = Modifier.weight(1f),
                    badge = SyncSaveBadge.PLAYED_LAST.takeIf { side == newest },
                    enabled = !editor.linking,
                    picked = picked,
                    smaller = picked && editor.looksSmaller,
                    actionKind = ButtonKind.Secondary,
                    actionTag = SyncTags.useSave(id),
                    actionFocus = entry.firstRow.takeIf { index == 0 },
                )
            }
        }
    }
}

@Composable
private fun reviewText(candidate: SyncCandidate, source: String?): String {
    val from = source?.let { candidate.side(it) }?.emulator ?: return stringResource(R.string.sync_editor_pick_source)
    val to = candidate.targets(from.id).map { syncAppName(it) }.joinToString()
    return if (candidate.withoutSave.isNotEmpty()) {
        stringResource(R.string.sync_editor_one_side, to, syncAppName(from))
    } else {
        stringResource(R.string.sync_editor_review, syncAppName(from), to)
    }
}

/** One app's save on a one-sided review: when it changed and its size, or No save yet. */
@Composable
private fun SyncSideCard(app: WatchedEmulator, candidate: SyncCandidate) {
    val colors = ThorSmTheme.colors
    val side = candidate.side(app.id)
    ControlsCard(Modifier.fillMaxWidth()) {
        SyncMemberChip(app)
        if (side == null) {
            Text(stringResource(R.string.sync_side_none), style = ThorSmTheme.type.body, color = colors.textTertiary)
        } else {
            Text(
                stringResource(R.string.sync_side_changed, formatEpoch(side.mtime), formatKb(side.bytes / BYTES_PER_KB)),
                style = ThorSmTheme.type.body,
                color = colors.textSecondary,
            )
        }
    }
}

/** The section's A and B hints, and on the review Start links. */
@Composable
private fun editorHints(step: SyncStep): List<GamepadHint> =
    if (step == SyncStep.REVIEW) {
        sectionHints(GamepadHint(stringResource(R.string.glyph_start), stringResource(R.string.sync_editor_link)))
    } else {
        sectionHints()
    }

private const val TAG = "SyncGroupEditorPane"
private const val BYTES_PER_KB = 1024L

@ThemePreviews
@NarrowPanePreviews
@Composable
private fun SyncEditorGamesPreview() {
    PreviewSurface { SyncGroupEditorPane(PreviewSync.editorGames, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
}

@ThemePreviews
@Composable
private fun SyncEditorReviewOneSidePreview() {
    PreviewSurface { SyncGroupEditorPane(PreviewSync.editorReviewOneSide, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
}

@ThemePreviews
@Composable
private fun SyncEditorReviewBothPreview() {
    PreviewSurface { SyncGroupEditorPane(PreviewSync.editorReviewBoth, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
}

@ThemePreviews
@Composable
private fun SyncEditorReviewPickedPreview() {
    PreviewSurface { SyncGroupEditorPane(PreviewSync.editorReviewPicked, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
}

@ThemePreviews
@NarrowPanePreviews
@Composable
private fun SyncEditorReviewShrinkPreview() {
    PreviewSurface { SyncGroupEditorPane(PreviewSync.editorReviewShrink, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
}

@ThemePreviews
@Composable
private fun SyncEditorReviewShrinkConfirmedPreview() {
    PreviewSurface { SyncGroupEditorPane(PreviewSync.editorReviewShrinkConfirmed, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
}

@ThemePreviews
@Composable
private fun SyncEditorEmptyPreview() {
    PreviewSurface { SyncGroupEditorPane(PreviewSync.editorEmpty, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
}

@ThemePreviews
@Composable
private fun SyncCandidateRowPreview() {
    PreviewSurface { SyncCandidateRow(PreviewSync.editorGames.candidates.last(), onPick = {}) }
}
