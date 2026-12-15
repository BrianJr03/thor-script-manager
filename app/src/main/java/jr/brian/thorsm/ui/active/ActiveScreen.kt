package jr.brian.thorsm.ui.active

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.Busy
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.settings.StartMode
import jr.brian.thorsm.domain.ActiveSource
import jr.brian.thorsm.domain.ActiveState
import jr.brian.thorsm.domain.CommandEstimate
import jr.brian.thorsm.domain.StartNewVersion
import jr.brian.thorsm.ui.CommandButton
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.CommandPlacement
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.commandEstimateText
import jr.brian.thorsm.ui.OutcomeBanner
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.apps.AppBackupsCard
import jr.brian.thorsm.ui.apps.AppBackupsIntent
import jr.brian.thorsm.ui.apps.AppBackupsPane
import jr.brian.thorsm.ui.apps.AppBackupsUiState
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.LiveMemoryStrip
import jr.brian.thorsm.ui.components.NotRunningYetCard
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.StoppedUnexpectedlyCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.components.runningLabel
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.focusWhenShown
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.snapshots.SnapshotsCard
import jr.brian.thorsm.ui.snapshots.SnapshotsIntent
import jr.brian.thorsm.ui.snapshots.SnapshotsPane
import jr.brian.thorsm.ui.snapshots.SnapshotsUiState
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.AppsPickerPane
import jr.brian.thorsm.ui.tools.EmulatorsPickerPane
import jr.brian.thorsm.ui.tools.GamesPickerPane
import jr.brian.thorsm.ui.tools.ToolsIntent
import jr.brian.thorsm.ui.tools.ToolsUiState
import jr.brian.thorsm.ui.tools.WatchedAppsCard
import jr.brian.thorsm.ui.tools.WatchedEmulatorsCard
import jr.brian.thorsm.ui.top.SectionPane
import java.time.LocalDateTime

/**
 * Which version is active, which ran last, whether it runs, and the controls for it. The watched apps come first,
 * then the controls, then the watched emulators, the snapshots and the app backups (longer cards, so they don't push
 * the controls down). A picker, the snapshot browser or the app backup picker replaces the pane, and closing it puts
 * focus back on the button that opened it.
 */
@Composable
fun ActiveScreen(
    state: ControlUiState,
    onIntent: (ControlIntent) -> Unit,
    tools: ToolsUiState,
    onToolsIntent: (ToolsIntent) -> Unit,
    onOpenBrowse: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    snapshots: SnapshotsUiState = SnapshotsUiState(),
    onSnapshotsIntent: (SnapshotsIntent) -> Unit = {},
    appBackups: AppBackupsUiState = AppBackupsUiState(),
    onAppBackupsIntent: (AppBackupsIntent) -> Unit = {},
) {
    val snapshot = state.snapshot
    val capabilities = snapshot.profile.capabilities
    val appsButton = remember { FocusRequester() }
    val emulatorsButton = remember { FocusRequester() }
    val snapshotsButton = remember { FocusRequester() }
    val appBackupsButton = remember { FocusRequester() }
    var returnFocus by remember { mutableStateOf<FocusRequester?>(null) }
    val appsPicker = tools.local.apps
    val emulatorsPicker = tools.local.emulators
    // Over Choose emulators when opened from there; its emulator gets focus back when it closes.
    tools.gamesPicker?.let { gamesPicker ->
        GamesPickerPane(gamesPicker, onToolsIntent, onLeaveLeft, modifier)
        CommandDialogs(state, onIntent)
        return
    }
    if (snapshots.open) {
        returnFocus = snapshotsButton
        SnapshotsPane(snapshots, snapshot.profile.name, onSnapshotsIntent, onLeaveLeft, modifier)
        CommandDialogs(state, onIntent)
        return
    }
    if (appBackups.open) {
        returnFocus = appBackupsButton
        AppBackupsPane(appBackups, snapshot.profile.name, onAppBackupsIntent, onLeaveLeft, modifier)
        CommandDialogs(state, onIntent)
        return
    }
    if (appsPicker != null) {
        returnFocus = appsButton
        AppsPickerPane(appsPicker, onToolsIntent, onLeaveLeft, modifier)
        CommandDialogs(state, onIntent)
        return
    }
    if (emulatorsPicker != null) {
        returnFocus = emulatorsButton
        EmulatorsPickerPane(emulatorsPicker, onToolsIntent, onLeaveLeft, modifier, games = tools.gamesOverview)
        CommandDialogs(state, onIntent)
        return
    }
    returnFocus?.let { target ->
        LaunchedEffect(target) {
            target.focusWhenShown(TAG) { "the Tools button that opened the closed pane" }
            returnFocus = null
        }
    }
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SectionHeader(stringResource(R.string.active_title), subtitle = stringResource(R.string.active_subtitle))
        snapshot.lastOutcome?.let { OutcomeBanner(it, state.appNames, onDismiss = { onIntent(ControlIntent.DismissOutcome) }) }
        if (snapshot.active.stoppedUnexpectedly) {
            StoppedUnexpectedlyCard(onStartAgain = { onIntent(ControlIntent.StartAgain) }, enabled = snapshot.busy == null)
        }
        state.notRunningYet?.let { notice ->
            NotRunningYetCard(
                notice = notice,
                onStart = { onIntent(ControlIntent.Run(notice.folder, notice.start)) },
                onHide = { onIntent(ControlIntent.HideNotRunningYet(notice.tag)) },
                modifier = Modifier.fillMaxWidth(),
                enabled = snapshot.busy == null,
            )
        }
        val target = snapshot.targetFolder
        if (snapshot.loaded && target == null) {
            NothingInstalledCard(onOpenBrowse)
        } else {
            if (target != null) {
                if (capabilities.watchedApps) {
                    WatchedAppsCard(tools.watched, enabled = snapshot.busy == null, onOpen = { onToolsIntent(ToolsIntent.OpenApps) }, openButton = appsButton)
                }
                ActiveControls(target, snapshot, state.startMode, onIntent)
                if (capabilities.watchedEmulators) {
                    WatchedEmulatorsCard(
                        emulators = tools.watchedEmulators,
                        scriptName = snapshot.profile.name,
                        saved = tools.local.emulatorsSaved,
                        enabled = snapshot.busy == null,
                        onOpen = { onToolsIntent(ToolsIntent.OpenEmulators) },
                        openButton = emulatorsButton,
                        games = tools.gamesOverview,
                        onGamesIntent = onToolsIntent,
                    )
                }
                if (snapshots.available) {
                    SnapshotsCard(
                        snapshots, snapshot.profile.name, enabled = snapshot.busy == null,
                        onOpen = { onSnapshotsIntent(SnapshotsIntent.Open) }, openButton = snapshotsButton,
                    )
                }
                if (appBackups.available) {
                    AppBackupsCard(
                        appBackups, snapshot.profile.name, enabled = snapshot.busy == null,
                        onOpen = { onAppBackupsIntent(AppBackupsIntent.Open) }, openButton = appBackupsButton,
                    )
                }
            }
            ActiveCard(snapshot.active, snapshot.rootAvailable, showMode = capabilities.modes, Modifier.testTag(ActiveTags.ACTIVE_CARD))
            LastRanCard(snapshot.active.lastRanFolder, snapshot.active.lastRanAt, Modifier.testTag(ActiveTags.LAST_RAN))
        }
        if (capabilities.liveMemory) LiveMemoryStrip(state.memory, Modifier.testTag(ActiveTags.LIVE_MEMORY))
    }
    CommandDialogs(state, onIntent)
}

@Composable
private fun NothingInstalledCard(onOpenBrowse: () -> Unit) {
    ControlsCard {
        Text(stringResource(R.string.active_none_installed), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        Text(stringResource(R.string.active_none_installed_body), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
        ThorButton(stringResource(R.string.active_open_browse), onOpenBrowse, Modifier.testTag(ActiveTags.OPEN_BROWSE), kind = ButtonKind.Primary)
    }
}

@Composable
fun RunningPill(running: Boolean?, modifier: Modifier = Modifier, stoppedUnexpectedly: Boolean = false) {
    val colors = ThorSmTheme.colors
    val label = runningLabel(running, stoppedUnexpectedly)
    when {
        stoppedUnexpectedly -> StatusPill(label, colors.warning, modifier)
        running == true -> StatusPill(label, colors.ram, modifier)
        running == false -> StatusPill(label, colors.textSecondary, modifier)
        else -> StatusPill(label, colors.warning, modifier)
    }
}

@Composable
private fun ActiveCard(active: ActiveState, rootAvailable: Boolean?, showMode: Boolean, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val none = stringResource(R.string.value_none)
    InfoCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Text(active.activeFolder ?: none, style = ThorSmTheme.type.title, color = colors.textPrimary, modifier = Modifier.weight(1f))
            RunningPill(active.running, Modifier.pillInRow(), stoppedUnexpectedly = active.stoppedUnexpectedly)
        }
        InfoRow(stringResource(R.string.label_pid), active.pid?.toString() ?: none)
        if (showMode) InfoRow(stringResource(R.string.label_mode), modeLabel(active.mode))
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
private fun LastRanCard(folder: String?, at: LocalDateTime?, modifier: Modifier = Modifier) {
    InfoCard(modifier) {
        Text(stringResource(R.string.last_ran_title), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        InfoRow(stringResource(R.string.label_version), folder ?: stringResource(R.string.value_none))
        InfoRow(stringResource(R.string.label_when), at?.let(::formatDateTime) ?: stringResource(R.string.value_none))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveControls(folder: String, snapshot: ScriptSnapshot, startMode: StartMode, onIntent: (ControlIntent) -> Unit) {
    val profile = snapshot.profile
    val run = { command: ScriptCommandSpec -> onIntent(ControlIntent.Run(folder, command)) }
    val commands = CommandPlacement.active(profile, snapshot.active.autostart, startMode)
    ControlsCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.controls_title, folder), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            // Unkeyed on purpose: when the autostart toggle flips to its other command, focus stays on that button.
            commands.forEach { CommandButton(it, run, Modifier.testTag(ActiveTags.command(it.id)), enabled = snapshot.canRun(it)) }
        }
        snapshot.busy?.let {
            Text(busyText(it), style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun busyText(busy: Busy): String =
    busy.estimate?.let { stringResource(R.string.busy_running_estimate, busy.folder, commandEstimateText(it)) }
        ?: stringResource(R.string.busy_running, busy.folder)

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

private const val TAG = "ActiveScreen"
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
            onOpenBrowse = {},
            onLeaveLeft = {},
        )
    }
}

@ThemePreviews
@Composable
private fun ActiveScreenBusyEstimatePreview() {
    PreviewSurface {
        val snapshot = PreviewData.snapshot
        val folder = snapshot.targetFolder.orEmpty()
        val command = snapshot.profile.commands.first()
        val busy = Busy(folder, command, CommandEstimate(45, CommandEstimate.Scale.SECONDS))
        ActiveScreen(
            state = ControlUiState(snapshot.copy(busy = busy)),
            onIntent = {},
            tools = ToolsUiState(snapshot),
            onToolsIntent = {},
            onOpenBrowse = {},
            onLeaveLeft = {},
        )
    }
}

@ThemePreviews
@Composable
private fun ActiveScreenNotRunningYetPreview() {
    PreviewSurface {
        val snapshot = PreviewData.snapshot
        ActiveScreen(
            state = ControlUiState(
                snapshot,
                notRunningYet = StartNewVersion.newerInstalledThanActive(snapshot.versions, snapshot.active, snapshot.profile),
            ),
            onIntent = {},
            tools = ToolsUiState(snapshot),
            onToolsIntent = {},
            onOpenBrowse = {},
            onLeaveLeft = {},
        )
    }
}

@ThemePreviews
@Composable
private fun ActiveScreenStoppedUnexpectedlyPreview() {
    PreviewSurface {
        val snapshot = PreviewData.snapshot.copy(active = PreviewData.snapshot.active.copy(running = false, pid = null, statusRunning = true))
        ActiveScreen(
            state = ControlUiState(snapshot),
            onIntent = {},
            tools = ToolsUiState(snapshot),
            onToolsIntent = {},
            onOpenBrowse = {},
            onLeaveLeft = {},
        )
    }
}
