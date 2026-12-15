package jr.brian.thorsm.ui.snapshots

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.EmulatorIcon
import jr.brian.thorsm.ui.tools.ListEntryFocus
import jr.brian.thorsm.ui.tools.ListEntryFocusEffect
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.emulatorName
import jr.brian.thorsm.ui.tools.rememberListEntryFocus

/**
 * Copy save to…, in place of a PC app's snapshots: pick the game, the target app and its container, then review what
 * SaveScript would write. Start (or Copy) on the review asks first ([CopySaveDialog]). B goes back a step, then to the
 * snapshots; Left goes to the rail. Each step starts on its first row.
 */
@Composable
fun CopySavePane(
    state: SnapshotsUiState,
    flow: CopyFlow,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val startToCopy = Modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.ButtonStart || flow.step != CopyStep.REVIEW) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) onIntent(SnapshotsIntent.AskCopy)
        true
    }
    Column(modifier.fillMaxSize().then(startToCopy), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        // Its own list per step, so each starts at the top with its first row focused.
        key(flow.step) {
            CopyStepList(state, flow, onIntent, onLeaveLeft, Modifier.weight(1f).fillMaxWidth())
        }
        GamepadHints(copyHints(flow.step))
    }
    if (flow.confirm) {
        CopySaveDialog(state, flow, onConfirm = { onIntent(SnapshotsIntent.ConfirmCopy) }, onCancel = { onIntent(SnapshotsIntent.CancelCopy) })
    }
}

/** The step's header, then its rows: games, apps, containers, or the review. */
@Composable
private fun CopyStepList(
    state: SnapshotsUiState,
    flow: CopyFlow,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entry = rememberListEntryFocus()
    val rows = copyRowCount(state, flow)
    ListEntryFocusEffect(entry, hasRows = rows > 0, logTag = TAG)
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        item(key = HEADER) { CopyHeader(state, flow, entry, onIntent) }
        when (flow.step) {
            CopyStep.GAME -> gameRows(flow, entry, onIntent, onLeaveLeft)
            CopyStep.APP -> appRows(state.copyApps, flow, entry, onIntent, onLeaveLeft)
            CopyStep.CONTAINER -> containerRows(flow, state, entry, onIntent, onLeaveLeft)
            CopyStep.REVIEW -> reviewItems(state, flow, entry, onIntent, onLeaveLeft)
        }
        item(key = LIST_END) { Spacer(Modifier.height(ThorSmTheme.spacing.xs)) }
    }
}

/** How many focusable rows the step has, so focus moves into the list once it has some. */
private fun copyRowCount(state: SnapshotsUiState, flow: CopyFlow): Int = when (flow.step) {
    CopyStep.GAME -> flow.games.size
    CopyStep.APP -> state.copyApps.size
    CopyStep.CONTAINER -> (flow.containers as? CopyContainers.Ready)?.containers?.size ?: 0
    CopyStep.REVIEW -> flow.readyPlan?.takeIf { it.refusal == null }?.files?.size ?: 0
}

/** "Copy GTA IV's save", the step, the way the save goes once the target is picked, and Back (and Copy on the review). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CopyHeader(state: SnapshotsUiState, flow: CopyFlow, entry: ListEntryFocus, onIntent: (SnapshotsIntent) -> Unit) {
    val spacing = ThorSmTheme.spacing
    val colors = ThorSmTheme.colors
    val title = flow.chosenGame?.name ?: emulatorTitle(state, flow.source)
    Column(Modifier.fillMaxWidth().padding(bottom = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        SectionHeader(
            stringResource(R.string.copy_save_title, title),
            compact = true,
            subtitle = stringResource(R.string.copy_save_step, flow.stepNumber, CopyFlow.STEPS),
        )
        Text(stepPrompt(state, flow), style = ThorSmTheme.type.body, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ThorButton(
                stringResource(R.string.hint_back), { onIntent(SnapshotsIntent.Back) },
                entry.waitingModifier.testTag(SnapshotsTags.COPY_BACK), focusRequester = entry.waiting,
            )
            if (flow.step == CopyStep.REVIEW) {
                ThorButton(
                    stringResource(R.string.copy_save_start), { onIntent(SnapshotsIntent.AskCopy) }, Modifier.testTag(SnapshotsTags.COPY_START),
                    kind = ButtonKind.Primary,
                    enabled = flow.canStart && state.canCopy,
                )
            }
        }
    }
}

/** What the step asks, or on the review the way the save goes: "GameHub Lite → GameNative · Local game · GTA IV". */
@Composable
private fun stepPrompt(state: SnapshotsUiState, flow: CopyFlow): String = when (flow.step) {
    CopyStep.GAME -> stringResource(R.string.copy_save_pick_game)
    CopyStep.APP -> stringResource(R.string.copy_save_pick_app)
    CopyStep.CONTAINER -> stringResource(R.string.copy_save_pick_container)
    CopyStep.REVIEW -> stringResource(
        R.string.copy_save_route,
        emulatorTitle(state, flow.source),
        emulatorTitle(state, flow.app.orEmpty()),
        chosenContainerLabel(flow),
    )
}

/** The name screens give the emulator [id]: its app's name when known, else the id. */
@Composable
internal fun emulatorTitle(state: SnapshotsUiState, id: String): String =
    (state.copyApps.firstOrNull { it.id == id } ?: state.emulators.firstOrNull { it.id == id }?.emulator)?.let { emulatorName(it) } ?: id

/** The picked container's name, from the containers step. */
@Composable
internal fun chosenContainerLabel(flow: CopyFlow): String =
    (flow.containers as? CopyContainers.Ready)?.containers?.firstOrNull { it.id == flow.container }?.label?.resolve() ?: flow.container.orEmpty()

private fun LazyListScope.gameRows(flow: CopyFlow, entry: ListEntryFocus, onIntent: (SnapshotsIntent) -> Unit, onLeaveLeft: () -> Unit) {
    itemsIndexed(flow.games, key = { _, game -> game.key }) { index, game ->
        CopyChoiceRow(
            title = game.name,
            detail = game.location.path,
            onPick = { onIntent(SnapshotsIntent.CopyPickGame(game.key)) },
            onLeaveLeft = onLeaveLeft,
            modifier = Modifier.testTag(SnapshotsTags.copyGame(game.key)).firstRow(index, entry),
        )
    }
}

private fun LazyListScope.appRows(
    apps: List<WatchedEmulator>,
    flow: CopyFlow,
    entry: ListEntryFocus,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
) {
    itemsIndexed(apps, key = { _, app -> app.id }) { index, app ->
        CopyChoiceRow(
            title = emulatorName(app),
            detail = if (app.id == flow.source) stringResource(R.string.copy_save_this_app) else null,
            onPick = { onIntent(SnapshotsIntent.CopyPickApp(app.id)) },
            onLeaveLeft = onLeaveLeft,
            modifier = Modifier.testTag(SnapshotsTags.copyApp(app.id)).firstRow(index, entry),
            app = app,
        )
    }
}

private fun LazyListScope.containerRows(
    flow: CopyFlow,
    state: SnapshotsUiState,
    entry: ListEntryFocus,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
) {
    when (val containers = flow.containers) {
        null, CopyContainers.Loading -> item(key = NOTE) { CopyNote(stringResource(R.string.copy_save_loading_containers), ThorSmTheme.colors.accent) }
        is CopyContainers.Failed -> item(key = NOTE) { CopyNote(containers.reason.resolve(), ThorSmTheme.colors.danger) }
        is CopyContainers.Ready -> {
            if (containers.containers.isEmpty()) {
                item(key = NOTE) {
                    CopyNote(stringResource(R.string.copy_save_no_containers, emulatorTitle(state, flow.app.orEmpty())), ThorSmTheme.colors.textSecondary)
                }
            }
            itemsIndexed(containers.containers, key = { _, c -> c.id }) { index, container ->
                CopyChoiceRow(
                    title = container.label.resolve(),
                    detail = null,
                    onPick = { onIntent(SnapshotsIntent.CopyPickContainer(container.id)) },
                    onLeaveLeft = onLeaveLeft,
                    modifier = Modifier.testTag(SnapshotsTags.copyContainer(container.id)).firstRow(index, entry),
                    pill = if (container.hasGame) stringResource(R.string.copy_save_has_game) else null,
                )
            }
        }
    }
}

/** The list's first row also takes the entry focus. */
internal fun Modifier.firstRow(index: Int, entry: ListEntryFocus): Modifier = if (index == 0) focusRequester(entry.firstRow) else this

/** One choice in a step: an app's icon when it's an app, its title, a second line and a Has this game pill. */
@Composable
private fun CopyChoiceRow(
    title: String,
    detail: String?,
    onPick: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    app: WatchedEmulator? = null,
    pill: String? = null,
) {
    val colors = ThorSmTheme.colors
    BrowserRow(onPick, onFocused = {}, onLeaveLeft = onLeaveLeft, tall = detail != null, modifier = modifier) {
        app?.let { EmulatorIcon(it) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xxs)) {
            Text(title, style = ThorSmTheme.type.subtitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            detail?.let { Text(it, style = ThorSmTheme.type.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        pill?.let { StatusPill(it, colors.success, Modifier.pillInRow()) }
    }
}

/** A line of text in a step's list: loading, or why there's nothing to pick. */
@Composable
internal fun CopyNote(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(text, style = ThorSmTheme.type.body, color = color, modifier = modifier.padding(vertical = ThorSmTheme.spacing.xs))
}

/** A picks, B goes back, and on the review Start copies. */
@Composable
private fun copyHints(step: CopyStep): List<GamepadHint> = buildList {
    add(GamepadHint(stringResource(R.string.glyph_a), stringResource(R.string.hint_select)))
    add(GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_back)))
    if (step == CopyStep.REVIEW) add(GamepadHint(stringResource(R.string.glyph_start), stringResource(R.string.copy_save_start)))
}

private const val TAG = "CopySavePane"

// List keys of the items that aren't rows; keys and ids never hold a NUL, so they can't clash.
private const val HEADER = "\u0000header"
internal const val NOTE = "\u0000note"
private const val LIST_END = "\u0000end"

@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 440)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 440)
internal annotation class CopyPreviews

@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 440, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 440, fontScale = 2f)
internal annotation class CopyLargeFontPreviews

@CopyPreviews
@Composable
private fun CopySaveGamePreview() {
    PreviewSurface { CopySavePane(PreviewCopy.state, PreviewCopy.flow, onIntent = {}, onLeaveLeft = {}) }
}

@CopyPreviews
@Composable
private fun CopySaveAppPreview() {
    PreviewSurface { CopySavePane(PreviewCopy.state, PreviewCopy.flowApp, onIntent = {}, onLeaveLeft = {}) }
}

@CopyPreviews
@Composable
private fun CopySaveContainerPreview() {
    PreviewSurface { CopySavePane(PreviewCopy.state, PreviewCopy.flowContainer, onIntent = {}, onLeaveLeft = {}) }
}
