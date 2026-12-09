package jr.brian.thorsm.ui.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jr.brian.thorsm.R
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.ui.CommandButton
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.CommandPlacement
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.ControlViewModel
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.active.RunningPill
import jr.brian.thorsm.ui.active.autostartLabel
import jr.brian.thorsm.ui.active.modeLabel
import jr.brian.thorsm.ui.code.CodePanel
import jr.brian.thorsm.ui.commandLabel
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.Sparkline
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.focus.PaddedBringIntoView
import jr.brian.thorsm.ui.formatKb
import jr.brian.thorsm.ui.profileViewModel
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.ScriptSwitcherViewModel

/**
 * The control panel with its own [ControlViewModel]: the bottom screen, or a side panel on a single screen. It shows
 * the script picked on the rail, and names it when there is more than one.
 */
@Composable
fun ControlPanelRoute(modifier: Modifier = Modifier, requestInitialFocus: Boolean = false, inline: Boolean = false) {
    val switcher: ScriptSwitcherViewModel = hiltViewModel()
    val profile by switcher.activeProfile.collectAsStateWithLifecycle()
    val switcherState by switcher.state.collectAsStateWithLifecycle()
    val vm = profileViewModel<ControlViewModel, ControlViewModel.Factory>(profile.id) { factory, id -> factory.create(id) }
    val state by vm.state.collectAsStateWithLifecycle()
    // While the top screen's Code section is open, the bottom screen explains its focused line.
    if (state.codeOpen && !inline) {
        CodePanel(state.codeFocus, modifier.background(ThorSmTheme.colors.bg))
    } else {
        ControlPanel(state, vm::onIntent, modifier, requestInitialFocus, scriptName = profile.name.takeIf { switcherState.visible })
    }
}

/**
 * Compact control panel: running state, version/package, mode, a live free/file cache sparkline, and big buttons for
 * the script's commands on the active (or last run) version (Start plus / Start / Stop / Report for AynRamScript).
 * Commands past the 2x2 grid go under More….
 */
@Composable
fun ControlPanel(
    state: ControlUiState,
    onIntent: (ControlIntent) -> Unit,
    modifier: Modifier = Modifier,
    requestInitialFocus: Boolean = false,
    /** The script's name, shown in place of the app's when there is more than one script. */
    scriptName: String? = null,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val snapshot = state.snapshot
    val folder = snapshot.targetFolder
    val startFocus = remember { FocusRequester() }
    if (requestInitialFocus && folder != null) {
        LaunchedEffect(Unit) { runCatching { startFocus.requestFocus() } }
    }
    PaddedBringIntoView {
        BoxWithConstraints(modifier.fillMaxSize().background(colors.bg)) {
            // The Thor's bottom screen is wider than tall: info on the left, the big buttons on the right.
            val wide = maxWidth > maxHeight
            val info: @Composable ColumnScope.() -> Unit = {
                PanelHeader(state, scriptName)
                when {
                    snapshot.loaded && !snapshot.storageGranted -> PanelNote(stringResource(R.string.panel_need_access))
                    snapshot.loaded && folder == null -> PanelNote(stringResource(R.string.panel_need_install))
                    else -> {
                        if (snapshot.profile.capabilities.liveMemory) PanelMemory(state.memory)
                        PanelOutcome(snapshot.lastOutcome, snapshot.busy?.command)
                    }
                }
            }
            val controls: @Composable ColumnScope.() -> Unit = {
                if (folder != null && snapshot.storageGranted) {
                    PanelButtons(folder, snapshot.profile, snapshot.busy != null, onIntent, startFocus)
                }
                GamepadHints(
                    listOf(
                        GamepadHint(stringResource(R.string.glyph_a), stringResource(R.string.hint_select)),
                        GamepadHint(stringResource(R.string.glyph_dpad), stringResource(R.string.hint_move)),
                    ),
                )
            }
            if (wide) {
                Row(Modifier.fillMaxSize().padding(spacing.lg), horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                        content = info,
                    )
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
                        content = controls,
                    )
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    info()
                    controls()
                }
            }
        }
    }
    CommandDialogs(state, onIntent)
}

@Composable
private fun PanelHeader(state: ControlUiState, scriptName: String?) {
    val colors = ThorSmTheme.colors
    val active = state.snapshot.active
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(scriptName ?: stringResource(R.string.app_title), style = ThorSmTheme.type.subtitle, color = colors.ram, modifier = Modifier.weight(1f))
        RunningPill(active.running)
    }
    Text(
        state.snapshot.targetFolder ?: stringResource(R.string.value_none),
        style = ThorSmTheme.type.display,
        color = colors.textPrimary,
    )
    if (state.snapshot.profile.capabilities.modes) {
        Text(
            stringResource(R.string.panel_mode_line, modeLabel(active.mode), autostartLabel(active.autostart)),
            style = ThorSmTheme.type.body,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun PanelNote(text: String) {
    InfoCard { Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary) }
}

@Composable
private fun PanelMemory(memory: List<MemInfo>) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val latest = memory.lastOrNull()
    InfoCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
            PanelMetric(stringResource(R.string.live_free), latest?.let { formatKb(it.freeKb) }, colors.ram, Modifier.weight(1f))
            PanelMetric(stringResource(R.string.live_cached), latest?.let { formatKb(it.cachedKb) }, colors.cache, Modifier.weight(1f))
        }
        val sparkModifier = Modifier.fillMaxWidth().height(spacing.sparklineHeight)
        Sparkline(memory.map { it.freeKb.toFloat() }, colors.ram, stringResource(R.string.live_free_trend), sparkModifier)
        Sparkline(memory.map { it.cachedKb.toFloat() }, colors.cache, stringResource(R.string.live_cached_trend), sparkModifier)
    }
}

@Composable
private fun PanelMetric(label: String, value: String?, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
        Text(value ?: stringResource(R.string.value_none), style = ThorSmTheme.type.metric, color = color)
    }
}

@Composable
private fun PanelOutcome(outcome: CommandOutcome?, busy: ScriptCommandSpec?) {
    val colors = ThorSmTheme.colors
    val text = when {
        busy != null -> stringResource(R.string.panel_busy, commandLabel(busy).resolve())
        outcome is CommandOutcome.Done && outcome.command.kind == CommandKind.REPORT -> stringResource(R.string.panel_report_ready)
        outcome is CommandOutcome.Done -> outcome.status?.state ?: stringResource(R.string.outcome_done, commandLabel(outcome.command).resolve(), outcome.folder)
        outcome is CommandOutcome.Failed -> outcome.message.resolve()
        else -> null
    } ?: return
    Text(text, style = ThorSmTheme.type.body, color = if (outcome is CommandOutcome.Failed) colors.danger else colors.textSecondary)
}

@Composable
private fun PanelButtons(
    folder: String,
    profile: ScriptProfile,
    busy: Boolean,
    onIntent: (ControlIntent) -> Unit,
    startFocus: FocusRequester,
) {
    val spacing = ThorSmTheme.spacing
    val run = { command: ScriptCommandSpec -> onIntent(ControlIntent.Run(folder, command)) }
    val grid = remember(profile) { CommandPlacement.panelGrid(CommandPlacement.panel(profile)) }
    val moreFocus = remember { FocusRequester() }
    var moreOpen by rememberSaveable(profile.id) { mutableStateOf(false) }
    var returnToMore by remember { mutableStateOf(false) }
    val slots = grid.buttons.map { PanelSlot.Command(it) } + listOfNotNull(PanelSlot.More.takeIf { grid.more.isNotEmpty() })
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        slots.chunked(PANEL_COLUMNS).forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                row.forEachIndexed { index, slot ->
                    val first = rowIndex == 0 && index == 0
                    when (slot) {
                        is PanelSlot.Command -> CommandButton(
                            slot.command, run, Modifier.weight(1f),
                            enabled = !busy, big = true, focusRequester = startFocus.takeIf { first },
                        )
                        PanelSlot.More -> ThorButton(
                            stringResource(R.string.panel_more), { moreOpen = true }, Modifier.weight(1f),
                            enabled = !busy, big = true, icon = Icons.Filled.MoreHoriz, focusRequester = moreFocus,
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
            runCatching { moreFocus.requestFocus() }
            returnToMore = false
        }
    }
}

/** One cell of the panel's grid: a command's big button, or More… for the commands that don't fit. */
private sealed interface PanelSlot {
    data class Command(val command: ScriptCommandSpec) : PanelSlot
    data object More : PanelSlot
}

private const val PANEL_COLUMNS = 2

@ThemePreviews
@Composable
private fun ControlPanelPreview() {
    PreviewSurface {
        val memory = (0 until 30).map { MemInfo(15_621_188, 2_500_000L + it * 50_000L, 9_000_000, 4_000_000L - it * 40_000L, 0) }
        ControlPanel(ControlUiState(PreviewData.snapshot, memory), {})
    }
}

@ThemePreviews
@Composable
private fun ControlPanelTwoScriptsPreview() {
    PreviewSurface {
        ControlPanel(ControlUiState(PreviewData.snapshot), {}, scriptName = PreviewData.snapshot.profile.name)
    }
}

@ThemePreviews
@Composable
private fun ControlPanelMorePreview() {
    PreviewSurface {
        val snapshot = PreviewData.snapshot
        val extra = ScriptCommandSpec("PREVIEW_BACKUP", "backup", emptyList(), CommandKind.ONESHOT)
        val profile = snapshot.profile.copy(commands = snapshot.profile.commands + extra)
        ControlPanel(ControlUiState(snapshot.copy(profile = profile)), {})
    }
}
