package jr.brian.thorsm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ManualRun
import jr.brian.thorsm.data.StatusWarning
import jr.brian.thorsm.data.WindowRun
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Dialogs that belong to running commands: confirm replacing the running version, the no-root instructions, and the
 * wait while AynRamScript's own window is open.
 */
@Composable
fun CommandDialogs(state: ControlUiState, onIntent: (ControlIntent) -> Unit) {
    state.pendingStart?.let { pending ->
        ThorDialog(
            title = stringResource(R.string.replace_title),
            confirm = DialogAction(stringResource(R.string.replace_confirm, pending.folder), { onIntent(ControlIntent.ConfirmStart) }, ButtonKind.Primary),
            dismiss = DialogAction(stringResource(R.string.action_cancel), { onIntent(ControlIntent.CancelStart) }),
            onDismiss = { onIntent(ControlIntent.CancelStart) },
        ) {
            DialogText(stringResource(R.string.replace_body, pending.runningFolder, pending.folder))
        }
    }
    state.snapshot.manualRun?.let { run ->
        ManualRunDialog(run, state.snapshot.profile.status.file, onCancel = { onIntent(ControlIntent.StopWatching) })
    }
    state.snapshot.windowRun?.let { run -> WindowRunDialog(run, onStopWaiting = { onIntent(ControlIntent.StopWatching) }) }
}

/**
 * A root start (8.5 and later) that opened AynRamScript's own window, which 8.8 and later call the menu ([WindowRun.menu]):
 * answer it there while the app waits.
 */
@Composable
fun WindowRunDialog(run: WindowRun, onStopWaiting: () -> Unit, modifier: Modifier = Modifier) {
    ThorDialog(
        title = stringResource(if (run.menu) R.string.menu_title else R.string.window_title),
        confirm = DialogAction(stringResource(R.string.action_stop_waiting), onStopWaiting),
        onDismiss = onStopWaiting,
        modifier = modifier,
    ) {
        DialogText(stringResource(if (run.menu) R.string.menu_body else R.string.window_body, run.folder))
        DialogText(stringResource(if (run.menu) R.string.menu_waiting else R.string.window_waiting))
    }
}

/**
 * No PServerBinder (e.g. Retroid): which file to pick in the firmware's Run script as Root, while the app waits for
 * [statusFile] to change.
 */
@Composable
fun ManualRunDialog(run: ManualRun, statusFile: String, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    ThorDialog(
        title = stringResource(R.string.manual_title),
        confirm = DialogAction(stringResource(R.string.action_cancel), onCancel),
        onDismiss = onCancel,
        modifier = modifier,
    ) {
        DialogText(stringResource(R.string.manual_body))
        Text(run.launcherPath, style = ThorSmTheme.type.mono, color = ThorSmTheme.colors.ram)
        DialogText(stringResource(R.string.manual_waiting, statusFile))
    }
}

/**
 * The result of the last command, with a dismiss button: a warning says what to do above the script's own words. The
 * script's words name apps by [appNames].
 */
@Composable
fun OutcomeBanner(outcome: CommandOutcome, appNames: Map<String, String>, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val scriptText = outcome.scriptText?.let { withAppNames(it, appNames) }
    val label = commandLabel(outcome.command).resolve()
    val (title, details, color) = when (outcome) {
        is CommandOutcome.Done -> Triple(
            stringResource(R.string.outcome_done, label, outcome.folder),
            listOfNotNull(outcome.notice?.resolve(), scriptText),
            colors.success,
        )
        is CommandOutcome.Warning -> Triple(
            stringResource(R.string.outcome_warning, label, outcome.folder),
            listOfNotNull(outcome.warning.advice.resolve(), scriptText),
            colors.warning,
        )
        is CommandOutcome.Failed -> Triple(
            stringResource(R.string.outcome_failed, label, outcome.folder),
            listOf(scriptText ?: outcome.message.resolve()),
            colors.danger,
        )
    }
    ControlsCard(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Text(title, style = ThorSmTheme.type.subtitle, color = color, modifier = Modifier.weight(1f))
            ThorButton(stringResource(R.string.action_dismiss), onDismiss)
        }
        details.forEach { Text(it, style = ThorSmTheme.type.body, color = colors.textSecondary) }
    }
}

@ThemePreviews
@Composable
private fun OutcomeBannerPreview() {
    PreviewSurface {
        OutcomeBanner(
            CommandOutcome.Done("8.3-16gb", AynRamScriptCommands.START_PLUS, StatusFile(null, "running (pid 28149), plus", false, "")),
            appNames = emptyMap(),
            onDismiss = {},
        )
    }
}

@ThemePreviews
@Composable
private fun OutcomeBannerAppNamesPreview() {
    PreviewSurface {
        OutcomeBanner(
            CommandOutcome.Done("8.6-auto", AynRamScriptCommands.START_PLUS, PreviewData.watchingStatus),
            appNames = PreviewData.appNames,
            onDismiss = {},
        )
    }
}

@ThemePreviews
@Composable
private fun OutcomeBannerFailedPreview() {
    PreviewSurface {
        OutcomeBanner(
            CommandOutcome.Failed("8.3-16gb", AynRamScriptCommands.STOP, UiText.Raw("stop failed: pid 1 is still there")),
            appNames = emptyMap(),
            onDismiss = {},
        )
    }
}

@ThemePreviews
@Composable
private fun OutcomeBannerWarningPreview() {
    PreviewSurface {
        OutcomeBanner(
            CommandOutcome.Warning(
                "v0.1.4",
                SaveScriptCommands.BACKUP_NOW,
                StatusFile(null, "now: 1 backed up, 0 unchanged, 0 missing, 1 unstable, 0 failed", false, ""),
                StatusWarning.STILL_CHANGING,
            ),
            appNames = emptyMap(),
            onDismiss = {},
        )
    }
}

@ThemePreviews
@Composable
private fun OutcomeBannerBusyPreview() {
    PreviewSurface {
        OutcomeBanner(
            CommandOutcome.Warning(
                "v0.1.4",
                SaveScriptCommands.BACKUP_NOW,
                StatusFile(null, "now: another snapshot is in progress", false, ""),
                StatusWarning.BUSY,
            ),
            appNames = emptyMap(),
            onDismiss = {},
        )
    }
}

@ThemePreviews
@Composable
private fun ManualRunDialogPreview() {
    PreviewSurface {
        ManualRunDialog(
            ManualRun("8.3-16gb", AynRamScriptCommands.STOP, "${PreviewData.versions.last().shellPath}/dropcache_stop.sh", null),
            statusFile = "dropcache_status.txt",
            onCancel = {},
        )
    }
}

@ThemePreviews
@Composable
private fun WindowRunDialogPreview() {
    PreviewSurface {
        WindowRunDialog(WindowRun("8.6-auto", AynRamScriptCommands.START_PLUS, null), onStopWaiting = {})
    }
}

@ThemePreviews
@Composable
private fun MenuRunDialogPreview() {
    PreviewSurface {
        WindowRunDialog(WindowRun("8.8-auto", AynRamScriptCommands.START_PLUS, null, menu = true), onStopWaiting = {})
    }
}
