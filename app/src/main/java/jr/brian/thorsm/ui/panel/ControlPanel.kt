package jr.brian.thorsm.ui.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.Busy
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.StatusWarning
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.data.settings.StartMode
import jr.brian.thorsm.domain.CommandEstimate
import jr.brian.thorsm.ui.CommandButton
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.CommandPlacement
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.ControlViewModel
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.active.autostartLabel
import jr.brian.thorsm.ui.active.modeLabel
import jr.brian.thorsm.ui.apps.AppBackupsPanel
import jr.brian.thorsm.ui.apps.AppBackupsPanelViewModel
import jr.brian.thorsm.ui.code.CodePanel
import jr.brian.thorsm.ui.commandEstimateText
import jr.brian.thorsm.ui.commandLabel
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.StoppedUnexpectedlyCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.focus.PaddedBringIntoView
import jr.brian.thorsm.ui.focus.focusWhenShown
import jr.brian.thorsm.ui.profileViewModel
import jr.brian.thorsm.ui.progress.PreviewRuns
import jr.brian.thorsm.ui.progress.RunProgressCard
import jr.brian.thorsm.ui.progress.RunProgressIntent
import jr.brian.thorsm.ui.progress.RunProgressSlot
import jr.brian.thorsm.ui.progress.RunProgressViewModel
import jr.brian.thorsm.ui.snapshots.SnapshotsPanel
import jr.brian.thorsm.ui.snapshots.SnapshotsPanelViewModel
import jr.brian.thorsm.ui.theme.BottomScreenPreviews
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.GamesNoteCard
import jr.brian.thorsm.ui.tools.GamesNoteRoute
import jr.brian.thorsm.ui.tools.GamesPanel
import jr.brian.thorsm.ui.tools.GamesPanelViewModel
import jr.brian.thorsm.ui.tools.GamesSummary
import jr.brian.thorsm.ui.top.ScriptSwitcherIntent
import jr.brian.thorsm.ui.top.ScriptSwitcherUiState
import jr.brian.thorsm.ui.top.ScriptSwitcherViewModel
import jr.brian.thorsm.ui.withAppNames

/**
 * The control panel with its own [ControlViewModel]: the bottom screen, or a side panel on a single screen. It shows the
 * script picked on either screen, and picks one itself from its [ScriptAccordion].
 */
@Composable
fun ControlPanelRoute(modifier: Modifier = Modifier, requestInitialFocus: Boolean = false, inline: Boolean = false) {
    // Its own instance: on a single screen the top screen's switcher lives in the same activity, and opening this list
    // must not open the top screen's dialog too.
    val switcher: ScriptSwitcherViewModel = hiltViewModel(key = PANEL_SWITCHER_KEY)
    val profile by switcher.activeProfile.collectAsStateWithLifecycle()
    val scripts by switcher.state.collectAsStateWithLifecycle()
    val vm = profileViewModel<ControlViewModel, ControlViewModel.Factory>(profile.id) { factory, id -> factory.create(id) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { switcher.onIntent(ScriptSwitcherIntent.CheckNow) }
    // While a games picker is open on the top screen, the bottom screen shows its focused game.
    val games: GamesPanelViewModel = hiltViewModel()
    val gamesPanel by games.panel.collectAsStateWithLifecycle()
    val shownGames = gamesPanel
    // While the snapshot browser is open on the top screen, the bottom screen shows the focused snapshot.
    val snapshots: SnapshotsPanelViewModel = hiltViewModel()
    val snapshotsPanel by snapshots.panel.collectAsStateWithLifecycle()
    val shownSnapshots = snapshotsPanel
    // While the app backup picker is open on the top screen, the bottom screen shows the focused app.
    val appBackups: AppBackupsPanelViewModel = hiltViewModel()
    val appBackupsPanel by appBackups.panel.collectAsStateWithLifecycle()
    val shownAppBackups = appBackupsPanel
    // A long run's progress card, on top of whatever the bottom screen (or the side panel) shows.
    val runs = profileViewModel<RunProgressViewModel, RunProgressViewModel.Factory>(profile.id) { factory, id -> factory.create(id) }
    val runCard by runs.card.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { runs.onIntent(RunProgressIntent.Check) }
    val progress: @Composable (Modifier) -> Unit = { cardModifier -> RunProgressSlot(runCard, cardModifier) }
    // While the top screen's Code section is open, the bottom screen explains its focused line.
    if (state.codeOpen && !inline) {
        CodePanel(state.codeFocus, modifier.background(ThorSmTheme.colors.bg)) { RunProgressSlot(runCard, it, compact = true) }
    } else if (shownGames != null && !inline) {
        GamesPanel(shownGames, modifier.background(ThorSmTheme.colors.bg), progress)
    } else if (shownSnapshots != null && !inline) {
        SnapshotsPanel(shownSnapshots, modifier.background(ThorSmTheme.colors.bg), progress)
    } else if (shownAppBackups != null && !inline) {
        AppBackupsPanel(shownAppBackups, modifier.background(ThorSmTheme.colors.bg), progress)
    } else {
        ControlPanel(
            state, vm::onIntent, scripts, switcher::onIntent, modifier, requestInitialFocus,
            gamesNote = { GamesNoteRoute(profile.id, it) },
            progress = progress,
            runShowing = runCard != null,
        )
    }
}

/**
 * Compact control panel: the [ScriptAccordion] on top, and centered under it the live free/file cache graph (for a
 * script that has one) above big buttons for the script's commands on the active (or last run) version. On a wide
 * screen (the Thor's bottom screen) the buttons sit in one row of 4, on a narrow side panel in a 2x2 grid. Commands past
 * the 4th go under More….
 *
 * [gamesNote] is the gold note about games that aren't backed up (SaveScript), above the graph and buttons; it draws
 * nothing while there's nothing to say. [progress] is a long run's progress card, first under the accordion; while it
 * shows ([runShowing]) the busy line under the buttons stays hidden, so the run isn't told twice. [progress] draws
 * nothing while no run shows.
 */
@Composable
fun ControlPanel(
    state: ControlUiState,
    onIntent: (ControlIntent) -> Unit,
    scripts: ScriptSwitcherUiState,
    onScriptsIntent: (ScriptSwitcherIntent) -> Unit,
    modifier: Modifier = Modifier,
    requestInitialFocus: Boolean = false,
    gamesNote: @Composable (Modifier) -> Unit = {},
    progress: @Composable (Modifier) -> Unit = {},
    runShowing: Boolean = false,
) {
    val spacing = ThorSmTheme.spacing
    val snapshot = state.snapshot
    val folder = snapshot.targetFolder
    val startFocus = remember { FocusRequester() }
    val panelFocus = remember { FocusRequester() }
    val showsButtons = folder != null && snapshot.storageGranted
    // Once the script is read: its first command, else (nothing installed, no access, busy) the panel's first control.
    // Only once, so a script switch or a finished command doesn't pull focus back here.
    var initialFocusGiven by rememberSaveable { mutableStateOf(false) }
    if (requestInitialFocus && !initialFocusGiven && snapshot.loaded) {
        LaunchedEffect(Unit) {
            val target = if (showsButtons && snapshot.busy == null) startFocus else panelFocus
            target.focusWhenShown(TAG) { if (target == startFocus) "the Start button" else "the panel's first control" }
            initialFocusGiven = true
        }
    }
    PaddedBringIntoView {
        BoxWithConstraints(modifier.fillMaxSize().background(ThorSmTheme.colors.bg)) {
            // The Thor's bottom screen is wider than tall.
            val wide = maxWidth > maxHeight
            Column(
                Modifier
                    .fillMaxSize()
                    .focusRequester(panelFocus)
                    .focusGroup()
                    .padding(spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                ScriptAccordion(scripts, scriptDetail(snapshot), onScriptsIntent, compact = !wide)
                PanelBody(Modifier.weight(1f)) {
                    when {
                        snapshot.loaded && !snapshot.storageGranted -> PanelNote(stringResource(R.string.panel_need_access))
                        snapshot.loaded && folder == null -> PanelNote(stringResource(R.string.panel_need_install))
                        else -> {
                            progress(Modifier.widthIn(max = spacing.panelGraphMaxWidth).fillMaxWidth().padding(bottom = spacing.lg))
                            if (snapshot.active.stoppedUnexpectedly) {
                                StoppedUnexpectedlyCard(
                                    onStartAgain = { onIntent(ControlIntent.StartAgain) },
                                    modifier = Modifier
                                        .widthIn(max = spacing.panelGraphMaxWidth)
                                        .fillMaxWidth()
                                        .padding(bottom = spacing.lg),
                                    enabled = snapshot.busy == null,
                                    compact = true,
                                )
                            }
                            gamesNote(Modifier.widthIn(max = spacing.panelGraphMaxWidth).fillMaxWidth().padding(bottom = spacing.lg))
                            PanelLiveCards(snapshot.profile.capabilities.panelLiveCard(), state.memory, state.usage, snapshot.profile.name)
                            if (folder != null && showsButtons) {
                                val columns = if (wide) WIDE_COLUMNS else NARROW_COLUMNS
                                PanelButtons(folder, snapshot, state.startMode, onIntent, startFocus, columns)
                            }
                            PanelOutcome(snapshot.lastOutcome, snapshot.busy.takeUnless { runShowing }, state.appNames)
                        }
                    }
                }
            }
        }
    }
    CommandDialogs(state, onIntent)
}

/** "8.6-auto · Mode: Plus · Autostart: On": the version the panel runs, and the script's mode and autostart. */
@Composable
private fun scriptDetail(snapshot: ScriptSnapshot): String {
    val active = snapshot.active
    val detail = if (snapshot.profile.capabilities.modes) {
        stringResource(R.string.panel_mode_line, modeLabel(active.mode), autostartLabel(active.autostart))
    } else {
        stringResource(R.string.panel_autostart_line, autostartLabel(active.autostart))
    }
    val version = snapshot.targetFolder ?: return detail
    return stringResource(R.string.panel_script_detail, version, detail)
}

/** The space under the accordion: its content centered both ways, scrolling when it doesn't fit (a large font). */
@Composable
private fun PanelBody(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
private fun PanelNote(text: String) {
    InfoCard(Modifier.widthIn(max = ThorSmTheme.spacing.panelGraphMaxWidth).fillMaxWidth().testTag(PanelTags.NOTE)) {
        Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
    }
}

/**
 * The running command, or the last one's result: in the script's own words (apps by [appNames]) when it wrote some, or
 * what to do for a warning.
 */
@Composable
private fun PanelOutcome(outcome: CommandOutcome?, busy: Busy?, appNames: Map<String, String>) {
    val colors = ThorSmTheme.colors
    val scriptText = outcome?.scriptText?.let { withAppNames(it, appNames) }
    val text = when {
        busy != null -> busyText(busy)
        outcome is CommandOutcome.Done && outcome.notice != null -> listOfNotNull(outcome.notice.resolve(), scriptText).joinToString(LINE_BREAK)
        outcome is CommandOutcome.Done && outcome.command.kind == CommandKind.REPORT -> stringResource(R.string.panel_report_ready)
        outcome is CommandOutcome.Done -> scriptText ?: stringResource(R.string.outcome_done, commandLabel(outcome.command).resolve(), outcome.folder)
        outcome is CommandOutcome.Warning -> outcome.warning.advice.resolve()
        outcome is CommandOutcome.Failed -> scriptText ?: outcome.message.resolve()
        else -> null
    } ?: return
    val color = when (outcome) {
        is CommandOutcome.Warning -> colors.warning
        is CommandOutcome.Failed -> colors.danger
        else -> colors.textSecondary
    }
    Text(
        text,
        style = ThorSmTheme.type.body,
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .widthIn(max = ThorSmTheme.spacing.panelGraphMaxWidth)
            .padding(top = ThorSmTheme.spacing.md),
    )
}

@Composable
private fun busyText(busy: Busy): String {
    val label = commandLabel(busy.command).resolve()
    return busy.estimate?.let { stringResource(R.string.panel_busy_estimate, label, commandEstimateText(it)) }
        ?: stringResource(R.string.panel_busy, label)
}

/**
 * The commands as big buttons, [columns] to a row: one row of 4 on the wide bottom screen (icon above label, so longer
 * labels fit), a 2x2 grid on a narrow side panel. D-pad Left / Right moves along a row.
 */
@Composable
private fun PanelButtons(
    folder: String,
    snapshot: ScriptSnapshot,
    startMode: StartMode,
    onIntent: (ControlIntent) -> Unit,
    startFocus: FocusRequester,
    columns: Int,
) {
    val spacing = ThorSmTheme.spacing
    val profile = snapshot.profile
    val busy = snapshot.busy != null
    val stacked = columns > NARROW_COLUMNS
    val run = { command: ScriptCommandSpec -> onIntent(ControlIntent.Run(folder, command)) }
    val grid = remember(profile, startMode) { CommandPlacement.panelGrid(CommandPlacement.panel(profile, startMode)) }
    val moreFocus = remember { FocusRequester() }
    var moreOpen by rememberSaveable(profile.id) { mutableStateOf(false) }
    var returnToMore by remember { mutableStateOf(false) }
    val slots = grid.buttons.map { PanelSlot.Command(it) } + listOfNotNull(PanelSlot.More.takeIf { grid.more.isNotEmpty() })
    Column(
        Modifier.widthIn(max = spacing.panelGraphMaxWidth).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        slots.chunked(columns).forEachIndexed { rowIndex, row ->
            // As tall as the tallest button, so a label on two lines doesn't leave the others shorter.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                row.forEachIndexed { index, slot ->
                    val first = rowIndex == 0 && index == 0
                    when (slot) {
                        is PanelSlot.Command -> CommandButton(
                            slot.command, run, Modifier.weight(1f).fillMaxHeight().testTag(PanelTags.command(slot.command.id)),
                            enabled = snapshot.canRun(slot.command), big = true, focusRequester = startFocus.takeIf { first }, stacked = stacked,
                        )
                        PanelSlot.More -> ThorButton(
                            stringResource(R.string.panel_more), { moreOpen = true }, Modifier.weight(1f).fillMaxHeight().testTag(PanelTags.MORE),
                            enabled = !busy, big = true, icon = Icons.Filled.MoreHoriz, focusRequester = moreFocus, stacked = stacked,
                        )
                    }
                }
            }
        }
    }
    if (moreOpen) {
        val close = {
            moreOpen = false
            returnToMore = true
        }
        MoreCommandsDialog(
            grid.more,
            onRun = { command ->
                close()
                run(command)
            },
            onDismiss = close,
            enabled = !busy,
        )
    }
    if (returnToMore) {
        LaunchedEffect(Unit) {
            moreFocus.focusWhenShown(TAG) { "the More button" }
            returnToMore = false
        }
    }
}

/** One cell of the panel's grid: a command's big button, or More… for the commands that don't fit. */
private sealed interface PanelSlot {
    data class Command(val command: ScriptCommandSpec) : PanelSlot
    data object More : PanelSlot
}

private const val NARROW_COLUMNS = 2
private const val WIDE_COLUMNS = 4
private const val PANEL_SWITCHER_KEY = "panelScripts"
private const val LINE_BREAK = "\n"
private const val TAG = "ControlPanel"

private val PREVIEW_MEMORY = (0 until 30).map { MemInfo(15_621_188, 2_500_000L + it * 50_000L, 9_000_000, 4_000_000L - it * 40_000L, 0) }

private val PREVIEW_SAVE_SNAPSHOT = PreviewData.snapshot.copy(
    profile = SaveScriptProfile,
    versions = emptyList(),
    active = PreviewData.snapshot.active.copy(activeFolder = "v0.1.0", mode = null),
)

@BottomScreenPreviews
@Composable
private fun ControlPanelPreview() {
    PreviewSurface {
        ControlPanel(ControlUiState(PreviewData.snapshot, PREVIEW_MEMORY), {}, ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS), {})
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelAppNamesPreview() {
    PreviewSurface {
        val outcome = CommandOutcome.Done("8.3-16gb", AynRamScriptCommands.START_PLUS, PreviewData.watchingStatus)
        ControlPanel(
            ControlUiState(PreviewData.snapshot.copy(lastOutcome = outcome), PREVIEW_MEMORY, appNames = PreviewData.appNames),
            {},
            ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS),
            {},
        )
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelExpandedPreview() {
    PreviewSurface {
        ControlPanel(
            ControlUiState(PreviewData.snapshot, PREVIEW_MEMORY),
            {},
            ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS, open = true),
            {},
        )
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelSaveScriptPreview() {
    PreviewSurface {
        ControlPanel(ControlUiState(PREVIEW_SAVE_SNAPSHOT), {}, ScriptSwitcherUiState("savescript", PREVIEW_SCRIPTS), {})
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelWarningPreview() {
    PreviewSurface {
        val outcome = CommandOutcome.Warning(
            "v0.1.0",
            SaveScriptCommands.BACKUP_NOW,
            StatusFile(null, "now: 1 backed up, 0 unchanged, 0 missing, 1 unstable, 0 failed", false, ""),
            StatusWarning.STILL_CHANGING,
        )
        ControlPanel(
            ControlUiState(PREVIEW_SAVE_SNAPSHOT.copy(lastOutcome = outcome)),
            {},
            ScriptSwitcherUiState("savescript", PREVIEW_SCRIPTS),
            {},
        )
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelSelfUpdatedPreview() {
    PreviewSurface {
        val outcome = CommandOutcome.Done(
            "9.1-auto",
            AynRamScriptCommands.START_PLUS,
            StatusFile(null, "running (pid 28149), plus", true, ""),
            UiText.Res(R.string.notice_self_updated, listOf("AynRamScript", "9.1", "9.2")),
        )
        ControlPanel(ControlUiState(PreviewData.snapshot.copy(lastOutcome = outcome)), {}, ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS), {})
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelBusyEstimatePreview() {
    PreviewSurface {
        val busy = Busy("v0.1.0", SaveScriptCommands.BACKUP_NOW, CommandEstimate(1, CommandEstimate.Scale.MINUTES))
        ControlPanel(ControlUiState(PREVIEW_SAVE_SNAPSHOT.copy(busy = busy)), {}, ScriptSwitcherUiState("savescript", PREVIEW_SCRIPTS), {})
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelRunProgressPreview() {
    PreviewSurface {
        ControlPanel(
            ControlUiState(PREVIEW_SAVE_SNAPSHOT), {}, ScriptSwitcherUiState("savescript", PREVIEW_SCRIPTS), {},
            progress = { RunProgressCard(PreviewRuns.backingUp, it) },
            runShowing = true,
        )
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelGamesNotePreview() {
    PreviewSurface {
        ControlPanel(
            ControlUiState(PREVIEW_SAVE_SNAPSHOT), {}, ScriptSwitcherUiState("savescript", PREVIEW_SCRIPTS), {},
            gamesNote = { GamesNoteCard(GamesSummary.Unchosen(2), onOpen = {}, modifier = it) },
        )
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelStoppedUnexpectedlyPreview() {
    PreviewSurface {
        val snapshot = PREVIEW_SAVE_SNAPSHOT.copy(active = PREVIEW_SAVE_SNAPSHOT.active.copy(running = false, statusRunning = true))
        val scripts = listOf(PREVIEW_SCRIPTS[0], PREVIEW_SCRIPTS[1].copy(running = false, stoppedUnexpectedly = true))
        ControlPanel(ControlUiState(snapshot), {}, ScriptSwitcherUiState("savescript", scripts), {})
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelSingleScriptPreview() {
    PreviewSurface {
        ControlPanel(ControlUiState(PreviewData.snapshot, PREVIEW_MEMORY), {}, ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS.take(1)), {})
    }
}

@ThemePreviews
@Composable
private fun ControlPanelSidePreview() {
    PreviewSurface {
        ControlPanel(
            ControlUiState(PreviewData.snapshot, PREVIEW_MEMORY),
            {},
            ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS),
            {},
            Modifier.width(ThorSmTheme.spacing.sidePanelWidth),
        )
    }
}

@BottomScreenPreviews
@Composable
private fun ControlPanelMorePreview() {
    PreviewSurface {
        val snapshot = PreviewData.snapshot
        val extra = ScriptCommandSpec("PREVIEW_BACKUP", "backup", emptyList(), CommandKind.ONESHOT)
        val profile = snapshot.profile.copy(commands = snapshot.profile.commands + extra)
        ControlPanel(ControlUiState(snapshot.copy(profile = profile)), {}, ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS), {})
    }
}
