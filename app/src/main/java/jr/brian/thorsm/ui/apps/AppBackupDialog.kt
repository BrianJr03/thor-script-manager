package jr.brian.thorsm.ui.apps

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.CheckRow
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * Asks before backing up [confirm]'s app: what the script does and about how big it is, the private-data note, Skip
 * game installs for an app that has them, and a warning when it may not fit. Focus starts on Cancel.
 */
@Composable
fun AppBackupDialog(
    confirm: AppConfirm,
    scriptName: String,
    onToggleGameFiles: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    val label = confirm.row.label
    ThorDialog(
        title = stringResource(R.string.app_backups_confirm_title, label),
        confirm = DialogAction(stringResource(R.string.app_backups_confirm), onConfirm, ButtonKind.Danger),
        dismiss = DialogAction(stringResource(R.string.action_cancel), onDismiss),
        onDismiss = onDismiss,
        modifier = modifier,
        focusDismiss = true,
    ) {
        Text(
            stringResource(R.string.app_backups_confirm_body, scriptName, label, formatBytes(confirm.estimate)),
            style = body,
            color = colors.textSecondary,
        )
        Text(stringResource(R.string.app_backups_private_note), style = body, color = colors.warning)
        confirm.skipGameFiles?.let { skip ->
            CheckRow(
                stringResource(R.string.app_backups_skip_games), checked = skip, onToggle = onToggleGameFiles,
                modifier = Modifier.testTag(AppBackupsTags.SKIP_GAMES),
            )
            Text(stringResource(R.string.app_backups_skip_games_note), style = ThorSmTheme.type.caption, color = colors.textSecondary)
        }
        confirm.freeBytes?.let { free ->
            if (confirm.lowSpace) {
                Text(
                    stringResource(R.string.app_backups_low_space, formatBytes(confirm.estimate), formatBytes(free), scriptName),
                    style = body,
                    color = colors.danger,
                )
            } else {
                Text(stringResource(R.string.app_backups_free, formatBytes(free)), style = body, color = colors.textSecondary)
            }
        }
    }
}

@ThemePreviews
@Composable
private fun AppBackupDialogPreview() {
    PreviewSurface {
        AppBackupDialog(
            AppConfirm(PreviewAppBackups.gameHubRow, skipGameFiles = true, freeBytes = 4L * 1024 * 1024 * 1024),
            "SaveScript", onToggleGameFiles = {}, onConfirm = {}, onDismiss = {},
        )
    }
}
