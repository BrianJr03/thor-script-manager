package jr.brian.thorsm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.ScriptCommandSpec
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
    SaveScriptCommands.BACKUP_NOW.id to R.string.command_backup_now,
)

/** The command's label; a command no built-in profile has shows its arguments until profiles carry their own labels. */
fun commandLabel(command: ScriptCommandSpec): UiText =
    COMMAND_LABELS[command.id]?.let { UiText.Res(it) } ?: UiText.Raw(command.args)

/** Plus starts in the RAM color and stop in the danger color; everything else is a plain button. */
fun commandButtonKind(command: ScriptCommandSpec): ButtonKind = when {
    command.isStart && command.mode == AynRamScriptCommands.MODE_PLUS -> ButtonKind.Ram
    command.kind == CommandKind.STOP -> ButtonKind.Danger
    else -> ButtonKind.Secondary
}

fun commandIcon(command: ScriptCommandSpec): ImageVector? = when (command.kind) {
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
) {
    ThorButton(
        commandLabel(command).resolve(),
        { onRun(command) },
        modifier,
        kind = commandButtonKind(command),
        enabled = enabled,
        big = big,
        icon = commandIcon(command),
        focusRequester = focusRequester,
    )
}

/** A dialog button for [command], with its label and color. */
@Composable
fun commandDialogAction(command: ScriptCommandSpec, onRun: (ScriptCommandSpec) -> Unit): DialogAction =
    DialogAction(commandLabel(command).resolve(), { onRun(command) }, commandButtonKind(command))

@ThemePreviews
@Composable
private fun CommandButtonsPreview() {
    PreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            AynRamScriptProfile.commands.take(PREVIEW_COMMANDS).forEach { CommandButton(it, onRun = {}) }
        }
    }
}

private const val PREVIEW_COMMANDS = 4
