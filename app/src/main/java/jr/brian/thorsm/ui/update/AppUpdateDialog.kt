package jr.brian.thorsm.ui.update

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.BuildConfig
import jr.brian.thorsm.R
import jr.brian.thorsm.data.github.AppRelease
import jr.brian.thorsm.data.update.ApkInstaller
import jr.brian.thorsm.data.update.AppUpdateState
import jr.brian.thorsm.data.update.UpdateStatus
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ReleaseNotesBody
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.versions.ReleaseNotesText

/**
 * Whether [AppUpdateDialog] shows anything for this state: an update to offer, its download, the installer step, or a
 * failed install. The onboarding tour hides while it does.
 */
val AppUpdateState.showsDialog: Boolean
    get() = !dismissed && when (val s = status) {
        is UpdateStatus.Available, is UpdateStatus.Downloading, is UpdateStatus.WaitingForInstaller -> true
        is UpdateStatus.Failed -> s.duringInstall
        else -> false
    }

/** Offers a newer ThorSM: version, notes, then the download and install. Nothing while there's no update to show. */
@Composable
fun AppUpdateDialog(state: AppUpdateState, onIntent: (AppUpdateIntent) -> Unit) {
    if (!state.showsDialog) return
    val context = LocalContext.current
    val later = DialogAction(stringResource(R.string.update_later), { onIntent(AppUpdateIntent.Later) })
    when (val status = state.status) {
        is UpdateStatus.Available -> ThorDialog(
            title = stringResource(R.string.update_title),
            confirm = DialogAction(stringResource(R.string.update_install, status.release.version), { onIntent(AppUpdateIntent.Update) }, ButtonKind.Primary),
            dismiss = later,
            onDismiss = { onIntent(AppUpdateIntent.Later) },
            // Wide for the notes, which scroll on their own in the space left, so the buttons stay put.
            scrollBody = false,
            wide = true,
        ) {
            UpdateBody(status.release)
        }
        is UpdateStatus.Downloading -> ThorDialog(
            title = stringResource(R.string.update_title),
            confirm = DialogAction(stringResource(R.string.update_downloading), {}, ButtonKind.Primary),
            onDismiss = {},
            scrollBody = false,
            wide = true,
        ) {
            UpdateBody(status.release)
            DownloadProgress(status.bytes, status.total)
        }
        is UpdateStatus.WaitingForInstaller -> {
            val allowed = ApkInstaller.canInstall(context)
            ThorDialog(
                title = stringResource(R.string.update_title),
                confirm = DialogAction(
                    stringResource(if (allowed) R.string.update_open_installer else R.string.update_allow),
                    {
                        if (ApkInstaller.canInstall(context)) ApkInstaller.launch(context, status.apk) else ApkInstaller.openPermissionSettings(context)
                    },
                    ButtonKind.Primary,
                ),
                dismiss = later,
                onDismiss = { onIntent(AppUpdateIntent.Later) },
            ) {
                DialogText(stringResource(if (allowed) R.string.update_installer_body else R.string.update_allow_body))
            }
        }
        is UpdateStatus.Failed -> if (status.duringInstall) {
            ThorDialog(
                title = stringResource(R.string.update_failed_title),
                confirm = DialogAction(stringResource(R.string.action_close), { onIntent(AppUpdateIntent.Later) }),
                onDismiss = { onIntent(AppUpdateIntent.Later) },
            ) {
                DialogText(stringResource(R.string.update_failed_body, status.reason))
            }
        }
        else -> Unit
    }
}

/** The versions, then the release's full notes, which scroll (right stick too) when they don't fit. */
@Composable
private fun ColumnScope.UpdateBody(release: AppRelease) {
    DialogText(stringResource(R.string.update_body, release.version, BuildConfig.VERSION_NAME))
    val notes = remember(release.notes) { ReleaseNotesText.readable(release.notes) }
    if (notes.isNotEmpty()) ReleaseNotesBody(notes)
}

@Composable
private fun DownloadProgress(bytes: Long, total: Long) {
    val colors = ThorSmTheme.colors
    if (total > 0) {
        LinearProgressIndicator(progress = { bytes.toFloat() / total }, modifier = Modifier.fillMaxWidth(), color = colors.ram, trackColor = colors.surfaceHigh)
    } else {
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.ram, trackColor = colors.surfaceHigh)
    }
}
