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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import jr.brian.thorsm.data.script.ScriptCommand
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.ControlViewModel
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.active.RunningPill
import jr.brian.thorsm.ui.active.autostartLabel
import jr.brian.thorsm.ui.active.modeLabel
import jr.brian.thorsm.ui.code.CodePanel
import jr.brian.thorsm.ui.commandLabel
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.Sparkline
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.focus.PaddedBringIntoView
import jr.brian.thorsm.ui.formatKb
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** The control panel with its own [ControlViewModel]: the bottom screen, or a side panel on a single screen. */
@Composable
fun ControlPanelRoute(modifier: Modifier = Modifier, requestInitialFocus: Boolean = false, inline: Boolean = false) {
    val vm: ControlViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    // While the top screen's Code section is open, the bottom screen explains its focused line.
    if (state.codeOpen && !inline) {
        CodePanel(state.codeFocus, modifier.background(ThorSmTheme.colors.bg))
    } else {
        ControlPanel(state, vm::onIntent, modifier, requestInitialFocus)
    }
}

/**
 * Compact control panel: running state, version/package, mode, a live free/file cache sparkline, and big Start plus /
 * Start / Stop / Report buttons for the active (or last run) version.
 */
@Composable
fun ControlPanel(
    state: ControlUiState,
    onIntent: (ControlIntent) -> Unit,
    modifier: Modifier = Modifier,
    requestInitialFocus: Boolean = false,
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
                PanelHeader(state)
                when {
                    snapshot.loaded && !snapshot.storageGranted -> PanelNote(stringResource(R.string.panel_need_access))
                    snapshot.loaded && folder == null -> PanelNote(stringResource(R.string.panel_need_install))
                    else -> {
                        PanelMemory(state.memory)
                        PanelOutcome(snapshot.lastOutcome, snapshot.busy?.command)
                    }
                }
            }
            val controls: @Composable ColumnScope.() -> Unit = {
                if (folder != null && snapshot.storageGranted) PanelButtons(folder, snapshot.busy != null, onIntent, startFocus)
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
private fun PanelHeader(state: ControlUiState) {
    val colors = ThorSmTheme.colors
    val active = state.snapshot.active
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.app_title), style = ThorSmTheme.type.subtitle, color = colors.ram, modifier = Modifier.weight(1f))
        RunningPill(active.running)
    }
    Text(
        state.snapshot.targetFolder ?: stringResource(R.string.value_none),
        style = ThorSmTheme.type.display,
        color = colors.textPrimary,
    )
    Text(
        stringResource(R.string.panel_mode_line, modeLabel(active.mode), autostartLabel(active.autostart)),
        style = ThorSmTheme.type.body,
        color = colors.textSecondary,
    )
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
private fun PanelOutcome(outcome: CommandOutcome?, busy: ScriptCommand?) {
    val colors = ThorSmTheme.colors
    val text = when {
        busy != null -> stringResource(R.string.panel_busy, stringResource(commandLabel(busy)))
        outcome is CommandOutcome.Done && outcome.command == ScriptCommand.REPORT -> stringResource(R.string.panel_report_ready)
        outcome is CommandOutcome.Done -> outcome.status?.state ?: stringResource(R.string.outcome_done, stringResource(commandLabel(outcome.command)), outcome.folder)
        outcome is CommandOutcome.Failed -> outcome.message.resolve()
        else -> null
    } ?: return
    Text(text, style = ThorSmTheme.type.body, color = if (outcome is CommandOutcome.Failed) colors.danger else colors.textSecondary)
}

@Composable
private fun PanelButtons(folder: String, busy: Boolean, onIntent: (ControlIntent) -> Unit, startFocus: FocusRequester) {
    val spacing = ThorSmTheme.spacing
    fun run(command: ScriptCommand) = onIntent(ControlIntent.Run(folder, command))
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ThorButton(
                stringResource(R.string.command_start_plus), { run(ScriptCommand.START_PLUS) }, Modifier.weight(1f),
                kind = ButtonKind.Ram, enabled = !busy, big = true, icon = Icons.Filled.Bolt, focusRequester = startFocus,
            )
            ThorButton(
                stringResource(R.string.command_start), { run(ScriptCommand.START) }, Modifier.weight(1f),
                enabled = !busy, big = true, icon = Icons.Filled.PlayArrow,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ThorButton(
                stringResource(R.string.command_stop), { run(ScriptCommand.STOP) }, Modifier.weight(1f),
                kind = ButtonKind.Danger, enabled = !busy, big = true, icon = Icons.Filled.Stop,
            )
            ThorButton(
                stringResource(R.string.command_report), { run(ScriptCommand.REPORT) }, Modifier.weight(1f),
                enabled = !busy, big = true, icon = Icons.Filled.Description,
            )
        }
    }
}

@ThemePreviews
@Composable
private fun ControlPanelPreview() {
    PreviewSurface {
        val memory = (0 until 30).map { MemInfo(15_621_188, 2_500_000L + it * 50_000L, 9_000_000, 4_000_000L - it * 40_000L, 0) }
        ControlPanel(ControlUiState(PreviewData.snapshot, memory), {})
    }
}
