package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.ui.apps.backupTime
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Asks before [backup] of [app] is put back: when it's from, that the app is reinstalled from it (installed first when
 * it's gone, maybe an older version), what is replaced, that a backup of the app as it is now is taken first, that a
 * sign-in may be needed again, and that backups hold private data. Focus starts on Cancel, and B cancels, so a stray A
 * doesn't restore.
 */
@Composable
fun AppRestoreDialog(
    app: SnapshotApp,
    backup: AppBackup,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ThorDialog(
        title = stringResource(R.string.app_restore_title, app.name),
        confirm = DialogAction(stringResource(R.string.snapshots_restore), onConfirm, ButtonKind.Danger),
        dismiss = DialogAction(stringResource(R.string.action_cancel), onCancel),
        onDismiss = onCancel,
        focusDismiss = true,
        modifier = modifier,
    ) {
        AppRestoreDialogBody(app, backup)
    }
}

/** The confirmation's text, one short paragraph per thing to know. */
@Composable
private fun AppRestoreDialogBody(app: SnapshotApp, backup: AppBackup) {
    val name = app.name
    DialogText(stringResource(R.string.app_restore_when, backupTime(backup)))
    DialogText(stringResource(if (app.installed) R.string.app_restore_installed else R.string.app_restore_not_installed, name))
    val installed = app.installedVersion
    val saved = backup.versionName
    if (app.versionDiffers(backup) && installed != null && saved != null) DialogText(stringResource(R.string.app_restore_older, saved, installed))
    DialogText(stringResource(R.string.app_restore_replaces))
    if (app.installed) DialogText(stringResource(R.string.app_restore_safety, name))
    DialogText(stringResource(R.string.app_restore_sign_in, name))
    Text(stringResource(R.string.app_backups_private_note), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.warning)
}

/** The body only: a dialog draws in a window of its own, which previews leave out. */
@ThemePreviews
@Composable
private fun AppRestoreDialogBodyPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            AppRestoreDialogBody(PreviewAppSnapshots.settings, PreviewAppSnapshots.settings.backups.first())
        }
    }
}

@ThemePreviews
@Composable
private fun AppRestoreDialogBodyNotInstalledPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            AppRestoreDialogBody(PreviewAppSnapshots.gone, PreviewAppSnapshots.gone.backups.first())
        }
    }
}
