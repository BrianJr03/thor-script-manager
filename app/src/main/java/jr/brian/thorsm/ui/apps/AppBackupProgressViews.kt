package jr.brian.thorsm.ui.apps

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.apps.AppBackupResult
import jr.brian.thorsm.data.apps.appBackupResult
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.progress.RunEndLine
import jr.brian.thorsm.ui.progress.RunProgressBody
import jr.brian.thorsm.ui.progress.runTitle
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * The backup running in the background, or how the last one ended: while it runs the app, the phase, a bar of how much
 * it read, the amount and the time left, and that it can't be stopped; once it ended, done or why not, with Dismiss.
 * [label] names the app (its package when the picker doesn't list it). [startError] says the last one didn't start, and why.
 */
@Composable
fun AppBackupStatusCard(
    run: ProgressRun?,
    label: String?,
    startError: UiText?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (run == null && startError == null) return
    val colors = ThorSmTheme.colors
    val name = label ?: run?.shownSubject.orEmpty()
    ControlsCard(modifier.fillMaxWidth().testTag(AppBackupsTags.PROGRESS)) {
        val result = run?.appBackupResult
        when {
            startError != null -> RunEndLine(startError.resolve(), failed = true)
            run != null && result == null -> RunProgressBody(run, runTitle(run.command, name), elapsedSeconds = null)
            result is AppBackupResult.Done -> RunEndLine(doneText(name, result), failed = false)
            result is AppBackupResult.Failed -> RunEndLine(stringResource(R.string.app_backups_failed, name, result.reason.resolve()), failed = true)
        }
        if (startError != null || result != null) {
            ThorButton(stringResource(R.string.action_dismiss), onDismiss, Modifier.testTag(AppBackupsTags.DISMISS))
        } else {
            Text(stringResource(R.string.progress_no_cancel), style = ThorSmTheme.type.caption, color = colors.textSecondary)
        }
    }
}

@Composable
private fun doneText(label: String, done: AppBackupResult.Done): String =
    done.bytes?.let { stringResource(R.string.app_backups_done_size, label, formatBytes(it)) }
        ?: stringResource(R.string.app_backups_done, label)

@ThemePreviews
@Composable
private fun AppBackupStatusRunningPreview() {
    PreviewSurface { AppBackupStatusCard(PreviewAppBackups.running, "GameHub Lite", startError = null, onDismiss = {}) }
}

@ThemePreviews
@Composable
private fun AppBackupStatusDonePreview() {
    PreviewSurface { AppBackupStatusCard(PreviewAppBackups.done, "GameHub Lite", startError = null, onDismiss = {}) }
}

@ThemePreviews
@Composable
private fun AppBackupStatusFailedPreview() {
    PreviewSurface { AppBackupStatusCard(PreviewAppBackups.failed, "GameHub Lite", startError = null, onDismiss = {}) }
}

@ThemePreviews
@Composable
private fun AppBackupStatusRefusedPreview() {
    PreviewSurface { AppBackupStatusCard(run = null, label = null, startError = UiText.Res(R.string.progress_end_refused), onDismiss = {}) }
}
