package jr.brian.thorsm.ui.active

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.script.ScriptCommand
import jr.brian.thorsm.domain.ActiveSource
import jr.brian.thorsm.domain.ActiveState
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.OutcomeBanner
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.LiveMemoryStrip
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.AppsPickerPane
import jr.brian.thorsm.ui.tools.ToolsIntent
import jr.brian.thorsm.ui.tools.ToolsUiState
import jr.brian.thorsm.ui.tools.WatchedAppsCard
import jr.brian.thorsm.ui.top.SectionPane
import java.time.LocalDateTime

/**
 * Which version is active, which ran last, whether it runs, and the controls for it. The watched apps come first,
 * then the controls; the apps picker replaces the pane, and closing it puts focus back on Choose apps.
 */
@Composable
fun ActiveScreen(
    state: ControlUiState,
    onIntent: (ControlIntent) -> Unit,
    tools: ToolsUiState,
    onToolsIntent: (ToolsIntent) -> Unit,
    onOpenVersions: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot
    val appsButton = remember { FocusRequester() }
    var returnFocus by remember { mutableStateOf(false) }
    val picker = tools.local.apps
    if (picker != null) {
        returnFocus = true
        AppsPickerPane(picker, onToolsIntent, onLeaveLeft, modifier)
        CommandDialogs(state, onIntent)
        return
    }
    if (returnFocus) {
        LaunchedEffect(Unit) {
            runCatching { appsButton.requestFocus() }
            returnFocus = false
        }
    }
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SectionHeader(stringResource(R.string.active_title), subtitle = stringResource(R.string.active_subtitle))
        snapshot.lastOutcome?.let { OutcomeBanner(it, onDismiss = { onIntent(ControlIntent.DismissOutcome) }) }
        val target = snapshot.targetFolder
        if (snapshot.loaded && target == null) {
            NothingInstalledCard(onOpenVersions)
        } else {
            if (target != null) {
                WatchedAppsCard(enabled = snapshot.busy == null, onOpen = { onToolsIntent(ToolsIntent.OpenApps) }, openButton = appsButton)
                ActiveControls(target, snapshot, onIntent)
            }
            ActiveCard(snapshot.active, snapshot.rootAvailable)
            LastRanCard(snapshot.active.lastRanFolder, snapshot.active.lastRanAt)
        }
        LiveMemoryStrip(state.memory)
    }
    CommandDialogs(state, onIntent)
}

@Composable
private fun NothingInstalledCard(onOpenVersions: () -> Unit) {
    ControlsCard {
        Text(stringResource(R.string.active_none_installed), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        Text(stringResource(R.string.active_none_installed_body), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
        ThorButton(stringResource(R.string.active_open_versions), onOpenVersions, kind = ButtonKind.Primary)
    }
}

@Composable
fun RunningPill(running: Boolean?, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    when (running) {
        true -> StatusPill(stringResource(R.string.state_running), colors.ram, modifier)
        false -> StatusPill(stringResource(R.string.state_stopped), colors.textSecondary, modifier)
        null -> StatusPill(stringResource(R.string.state_unknown), colors.warning, modifier)
    }
}

@Composable
private fun ActiveCard(active: ActiveState, rootAvailable: Boolean?) {
    val colors = ThorSmTheme.colors
    val none = stringResource(R.string.value_none)
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Text(active.activeFolder ?: none, style = ThorSmTheme.type.title, color = colors.textPrimary, modifier = Modifier.weight(1f))
            RunningPill(active.running)
        }
        InfoRow(stringResource(R.string.label_pid), active.pid?.toString() ?: none)
        InfoRow(stringResource(R.string.label_mode), modeLabel(active.mode))
        InfoRow(stringResource(R.string.label_autostart), autostartLabel(active.autostart))
        InfoRow(
            stringResource(R.string.label_installed_copy),
            active.installedVersion?.let { stringResource(R.string.installed_copy_value, it, active.installedTuning ?: none) } ?: none,
        )
        InfoRow(stringResource(R.string.label_found_by), stringResource(sourceLabel(active.activeSource)))
        InfoRow(
            stringResource(R.string.label_root_shell),
            stringResource(if (rootAvailable == true) R.string.root_available else R.string.root_missing),
            valueColor = if (rootAvailable == true) colors.success else colors.warning,
        )
    }
}

@Composable
private fun LastRanCard(folder: String?, at: LocalDateTime?) {
    InfoCard {
        Text(stringResource(R.string.last_ran_title), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        InfoRow(stringResource(R.string.label_version), folder ?: stringResource(R.string.value_none))
        InfoRow(stringResource(R.string.label_when), at?.let(::formatDateTime) ?: stringResource(R.string.value_none))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveControls(folder: String, snapshot: ScriptSnapshot, onIntent: (ControlIntent) -> Unit) {
    var confirmUninstall by remember { mutableStateOf(false) }
    val busy = snapshot.busy != null
    fun run(command: ScriptCommand) = onIntent(ControlIntent.Run(folder, command))
    ControlsCard {
        Text(stringResource(R.string.controls_title, folder), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            ThorButton(stringResource(R.string.command_start_plus), { run(ScriptCommand.START_PLUS) }, kind = ButtonKind.Ram, enabled = !busy, icon = Icons.Filled.Bolt)
            ThorButton(stringResource(R.string.command_start), { run(ScriptCommand.START) }, enabled = !busy, icon = Icons.Filled.PlayArrow)
            ThorButton(stringResource(R.string.command_stop), { run(ScriptCommand.STOP) }, kind = ButtonKind.Danger, enabled = !busy, icon = Icons.Filled.Stop)
            val autostartOn = snapshot.active.autostart == true
            ThorButton(
                stringResource(if (autostartOn) R.string.command_autostart_off else R.string.command_autostart_on),
                { run(if (autostartOn) ScriptCommand.AUTOSTART_OFF else ScriptCommand.AUTOSTART_ON) },
                enabled = !busy,
            )
            ThorButton(stringResource(R.string.command_uninstall), { confirmUninstall = true }, kind = ButtonKind.Danger, enabled = !busy)
        }
        snapshot.busy?.let {
            Text(stringResource(R.string.busy_running, it.folder), style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
        }
    }
    if (confirmUninstall) {
        ThorDialog(
            title = stringResource(R.string.uninstall_title),
            confirm = DialogAction(stringResource(R.string.command_uninstall), { confirmUninstall = false; run(ScriptCommand.UNINSTALL) }, ButtonKind.Danger),
            dismiss = DialogAction(stringResource(R.string.action_cancel), { confirmUninstall = false }),
            onDismiss = { confirmUninstall = false },
        ) {
            DialogText(stringResource(R.string.uninstall_body))
        }
    }
}

@Composable
fun modeLabel(mode: String?): String = when (mode) {
    MODE_PLUS -> stringResource(R.string.mode_plus)
    MODE_BASIC -> stringResource(R.string.mode_basic)
    else -> stringResource(R.string.value_unknown)
}

@Composable
fun autostartLabel(on: Boolean?): String = when (on) {
    true -> stringResource(R.string.value_on)
    false -> stringResource(R.string.value_off)
    null -> stringResource(R.string.value_unknown)
}

private fun sourceLabel(source: ActiveSource): Int = when (source) {
    ActiveSource.RUNNING_COPY -> R.string.source_running_copy
    ActiveSource.LAST_START -> R.string.source_last_start
    ActiveSource.NONE -> R.string.source_none
}

private const val MODE_PLUS = "plus"
private const val MODE_BASIC = "basic"

@ThemePreviews
@Composable
private fun ActiveScreenPreview() {
    PreviewSurface {
        ActiveScreen(
            state = ControlUiState(PreviewData.snapshot),
            onIntent = {},
            tools = ToolsUiState(PreviewData.snapshot),
            onToolsIntent = {},
            onOpenVersions = {},
            onLeaveLeft = {},
        )
    }
}
