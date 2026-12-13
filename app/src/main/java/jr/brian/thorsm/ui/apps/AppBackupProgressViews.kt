package jr.brian.thorsm.ui.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.apps.AppBackupPhase
import jr.brian.thorsm.data.apps.AppBackupResult
import jr.brian.thorsm.data.apps.AppBackupRun
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.formatDuration
import jr.brian.thorsm.ui.performance.SizeBar
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.formatBytes
import java.time.Duration

/**
 * The backup running in the background, or how the last one ended: while it runs the app, the phase, a bar of how much
 * it read, the amount and the time left, and that it can't be stopped; once it ended, done or why not, with Dismiss.
 * [label] names the app (its package when the picker doesn't list it). [startError] is why the last one didn't start.
 */
@Composable
fun AppBackupStatusCard(
    run: AppBackupRun?,
    label: String?,
    startError: UiText?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (run == null && startError == null) return
    val colors = ThorSmTheme.colors
    val name = label ?: run?.packageName.orEmpty()
    ControlsCard(modifier.fillMaxWidth().testTag(AppBackupsTags.PROGRESS)) {
        val result = run?.result
        when {
            startError != null -> ResultLine(stringResource(R.string.app_backups_start_failed, startError.resolve()), failed = true)
            run != null && result == null -> AppBackupProgressBody(run, name)
            result is AppBackupResult.Done -> ResultLine(doneText(name, result), failed = false)
            result is AppBackupResult.Failed -> ResultLine(stringResource(R.string.app_backups_failed, name, result.reason.resolve()), failed = true)
        }
        if (startError != null || result != null) {
            ThorButton(stringResource(R.string.action_dismiss), onDismiss, Modifier.testTag(AppBackupsTags.DISMISS))
        } else {
            Text(stringResource(R.string.app_backups_no_cancel), style = ThorSmTheme.type.caption, color = colors.textSecondary)
        }
    }
}

/** A running backup: the app, the phase, the bar, the amount and the time left. Read out when the phase changes. */
@Composable
fun AppBackupProgressBody(run: AppBackupRun, label: String, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val progress = run.progress
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        Text(stringResource(R.string.app_backups_running_title, label), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(
            phaseText(progress?.phase),
            style = ThorSmTheme.type.body,
            color = colors.accent,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        SizeBar(progress?.fraction ?: 0f)
        if (progress != null && progress.total > 0) {
            Text(
                stringResource(R.string.app_backups_progress_amount, formatBytes(progress.done), formatBytes(progress.total)),
                style = ThorSmTheme.type.label,
                color = colors.textSecondary,
            )
        }
        run.secondsLeft?.let { seconds ->
            Text(
                stringResource(R.string.app_backups_time_left, formatDuration(Duration.ofSeconds(seconds))),
                style = ThorSmTheme.type.label,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun ResultLine(text: String, failed: Boolean) {
    Text(
        text,
        style = ThorSmTheme.type.body,
        color = if (failed) ThorSmTheme.colors.danger else ThorSmTheme.colors.success,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun doneText(label: String, done: AppBackupResult.Done): String =
    done.bytes?.let { stringResource(R.string.app_backups_done_size, label, formatBytes(it)) }
        ?: stringResource(R.string.app_backups_done, label)

/** What the backup does now, in the user's words. */
@Composable
fun phaseText(phase: AppBackupPhase?): String = stringResource(
    when (phase) {
        AppBackupPhase.STOP -> R.string.app_backups_phase_stop
        AppBackupPhase.APK -> R.string.app_backups_phase_apk
        AppBackupPhase.DATA -> R.string.app_backups_phase_data
        AppBackupPhase.EXT -> R.string.app_backups_phase_ext
        AppBackupPhase.FINISH -> R.string.app_backups_phase_finish
        else -> R.string.app_backups_phase_other
    },
)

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
