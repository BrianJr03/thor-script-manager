package jr.brian.thorsm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.domain.CommandEstimate
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** Button labels for the built-in commands, by command id. */
private val COMMAND_LABELS: Map<String, Int> = mapOf(
    AynRamScriptCommands.START_PLUS.id to R.string.command_start_plus,
    AynRamScriptCommands.START.id to R.string.command_start,
    AynRamScriptCommands.STOP.id to R.string.command_stop,
    AynRamScriptCommands.REPORT.id to R.string.command_report,
    AynRamScriptCommands.APPS.id to R.string.command_apps,
    AynRamScriptCommands.AUTOSTART_ON.id to R.string.command_autostart_on,
    AynRamScriptCommands.AUTOSTART_OFF.id to R.string.command_autostart_off,
    AynRamScriptCommands.UNINSTALL.id to R.string.command_uninstall,
    SaveScriptCommands.BACKUP_NOW.id to R.string.command_backup,
    SaveScriptCommands.EXPORT.id to R.string.command_export,
    SaveScriptCommands.IMPORT.id to R.string.command_import,
    SaveScriptCommands.APP_LIST.id to R.string.command_app_list,
    SaveScriptCommands.APP_BACKUP.id to R.string.command_app_backup,
    SaveScriptCommands.APP_RESTORE.id to R.string.command_app_restore,
    SaveScriptCommands.SYNC.id to R.string.command_sync,
)

/** Icons for built-in commands whose kind has none, by command id, so other commands of that kind stay as they are. */
private val COMMAND_ICONS: Map<String, ImageVector> = mapOf(
    SaveScriptCommands.BACKUP_NOW.id to Icons.Filled.SaveAlt,
)

/** The command's label; a command with no label of its own gets a generic one for its kind. */
fun commandLabel(command: ScriptCommandSpec): UiText = UiText.Res(COMMAND_LABELS[command.id] ?: kindLabel(command))

/**
 * The label on [command]'s button: plain Start for every start, since a script shows one Start whose mode is a setting
 * (the result and the run history still name the mode, see [commandLabel]).
 */
fun commandButtonLabel(command: ScriptCommandSpec): UiText =
    if (command.isStart) UiText.Res(R.string.command_start) else commandLabel(command)

/** A generic label for what [command] does, for commands [COMMAND_LABELS] doesn't name. */
private fun kindLabel(command: ScriptCommandSpec): Int = when (command.kind) {
    CommandKind.START -> R.string.command_start
    CommandKind.STOP -> R.string.command_stop
    CommandKind.REPORT -> R.string.command_report
    CommandKind.ONESHOT -> R.string.command_kind_run
    CommandKind.CONFIGURE -> R.string.command_kind_configure
    CommandKind.RESTORE -> R.string.command_kind_restore
    CommandKind.LIST -> R.string.command_kind_list
    CommandKind.TOGGLE -> when (command.turnsOn) {
        true -> R.string.command_kind_turn_on
        false -> R.string.command_kind_turn_off
        null -> R.string.command_kind_toggle
    }
}

/** "About 45 s" or "About 1 min": about how long a command takes ([CommandEstimate]). */
@Composable
fun commandEstimateText(estimate: CommandEstimate): String = when (estimate.scale) {
    CommandEstimate.Scale.SECONDS -> pluralStringResource(R.plurals.command_estimate_seconds, estimate.amount, estimate.amount)
    CommandEstimate.Scale.MINUTES -> pluralStringResource(R.plurals.command_estimate_minutes, estimate.amount, estimate.amount)
}

/** Plus starts in the RAM color and stop in the danger color; everything else is a plain button. */
fun commandButtonKind(command: ScriptCommandSpec): ButtonKind = when {
    command.isStart && command.mode == AynRamScriptCommands.MODE_PLUS -> ButtonKind.Ram
    command.kind == CommandKind.STOP -> ButtonKind.Danger
    else -> ButtonKind.Secondary
}

/** The command's own icon ([COMMAND_ICONS]), else its kind's; null for a kind that has none. */
fun commandIcon(command: ScriptCommandSpec): ImageVector? = COMMAND_ICONS[command.id] ?: when (command.kind) {
    CommandKind.START -> if (command.mode == AynRamScriptCommands.MODE_PLUS) Icons.Filled.Bolt else Icons.Filled.PlayArrow
    CommandKind.STOP -> Icons.Filled.Stop
    CommandKind.REPORT -> Icons.Filled.Description
    else -> null
}

/** A [ThorButton] for [command], with its label, color and icon. */
@Composable
fun CommandButton(
    command: ScriptCommandSpec,
    onRun: (ScriptCommandSpec) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    big: Boolean = false,
    focusRequester: FocusRequester? = null,
    stacked: Boolean = false,
) {
    ThorButton(
        commandButtonLabel(command).resolve(),
        { onRun(command) },
        modifier,
        kind = commandButtonKind(command),
        enabled = enabled,
        big = big,
        icon = commandIcon(command),
        focusRequester = focusRequester,
        stacked = stacked,
    )
}

/** A dialog button for [command], with its label and color. */
@Composable
fun commandDialogAction(command: ScriptCommandSpec, onRun: (ScriptCommandSpec) -> Unit): DialogAction =
    DialogAction(commandButtonLabel(command).resolve(), { onRun(command) }, commandButtonKind(command))

@ThemePreviews
@Composable
private fun CommandButtonsPreview() {
    PreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            AynRamScriptProfile.commands.take(PREVIEW_COMMANDS).forEach { CommandButton(it, onRun = {}) }
        }
    }
}

@ThemePreviews
@Composable
private fun SaveScriptCommandButtonsPreview() {
    PreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            SaveScriptProfile.commands.take(PREVIEW_COMMANDS).forEach { CommandButton(it, onRun = {}, big = true, stacked = true) }
        }
    }
}

private const val PREVIEW_COMMANDS = 4
