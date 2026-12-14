package jr.brian.thorsm.ui.progress

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.apps.AppBackupResult
import jr.brian.thorsm.data.apps.appBackupResult
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.data.progress.ProgressUnit
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunEnd
import jr.brian.thorsm.data.progress.RunPhases
import jr.brian.thorsm.data.progress.RunProgress
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.formatDuration
import jr.brian.thorsm.ui.performance.SizeBar
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.formatBytes
import jr.brian.thorsm.ui.withAppNames
import java.time.Duration

/**
 * [state]'s card, sliding in and out with the theme's motion (it snaps with reduced motion), so the controls under it
 * move smoothly instead of jumping. While it leaves, the last card stays drawn. [compact] is the slim card.
 */
@Composable
fun RunProgressSlot(state: RunCardUiState?, modifier: Modifier = Modifier, compact: Boolean = false) {
    val motion = ThorSmTheme.motion
    var last by remember { mutableStateOf(state) }
    if (state != null) last = state
    AnimatedVisibility(
        visible = state != null,
        modifier = modifier,
        enter = expandVertically(motion.standard()) + fadeIn(motion.standard()),
        exit = shrinkVertically(motion.standard()) + fadeOut(motion.standard()),
    ) {
        last?.let { RunProgressCard(it, compact = compact) }
    }
}

/**
 * The bottom screen's card for a long run: what runs and on what, then while it runs its phase, a bar and the amount
 * when the total is known, which emulator of how many, the time left (or how long it has run) and that it can't be
 * stopped; once it ended, what was done, or why not. [compact] shows only the title, phase and bar (the Code panel). It
 * takes no focus, so the controller stays on the top screen.
 */
@Composable
fun RunProgressCard(state: RunCardUiState, modifier: Modifier = Modifier, compact: Boolean = false) {
    val run = state.run
    val subject = state.label ?: run.shownSubject
    InfoCard(modifier.fillMaxWidth().testTag(RunProgressTags.CARD), focusable = false) {
        when (val end = run.end) {
            null -> {
                RunProgressBody(run, runTitle(run.command, subject), state.elapsedSeconds, compact = compact)
                if (!compact) {
                    Text(stringResource(R.string.progress_no_cancel), style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
                }
            }
            else -> RunEndBody(run, subject, end, state.appNames)
        }
    }
}

/**
 * A running run: its [title], phase (read out when it changes), part, bar, amount and time. [compact] keeps the title,
 * phase and bar.
 */
@Composable
fun RunProgressBody(run: ProgressRun, title: String, elapsedSeconds: Long?, modifier: Modifier = Modifier, compact: Boolean = false) {
    val colors = ThorSmTheme.colors
    val progress = run.progress
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        Text(title, style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(
            runPhaseText(run.command, progress),
            style = ThorSmTheme.type.body,
            color = colors.accent,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (!compact && progress != null && progress.parts > 1) {
            Text(stringResource(R.string.progress_part, progress.part, progress.parts), style = ThorSmTheme.type.label, color = colors.textSecondary)
        }
        progress?.fraction?.let { fraction ->
            SizeBar(fraction, Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) })
            if (!compact) Text(amountText(progress), style = ThorSmTheme.type.label, color = colors.textSecondary)
        }
        if (!compact) {
            val left = run.secondsLeft
            val time = when {
                left != null -> stringResource(R.string.progress_time_left, formatDuration(Duration.ofSeconds(left)))
                elapsedSeconds != null -> stringResource(R.string.progress_time_running, formatDuration(Duration.ofSeconds(elapsedSeconds)))
                else -> null
            }
            time?.let { Text(it, style = ThorSmTheme.type.label, color = colors.textSecondary) }
        }
    }
}

/**
 * An ended run: what was done ("Dolphin is restored."), or what wasn't with why under it. SaveScript's own words lose
 * their command word and show app names in place of packages ([appNames]); a refusal says another run was going.
 */
@Composable
private fun RunEndBody(run: ProgressRun, subject: String?, end: RunEnd, appNames: Map<String, String>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        val failure = end.failure
        when {
            failure == null -> RunEndLine(doneText(run, subject), failed = false)
            end is RunEnd.Refused -> RunEndLine(stringResource(R.string.progress_end_refused), failed = true)
            else -> {
                RunEndLine(failedText(run.command, subject), failed = true)
                val reason = if (failure is UiText.Raw) RunCard.reasonText(withAppNames(failure.text, appNames)) else failure.resolve()
                Text(reason, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
            }
        }
    }
}

/** How a run ended, in green or red, read out when it shows. */
@Composable
fun RunEndLine(text: String, failed: Boolean, modifier: Modifier = Modifier) {
    Text(
        text,
        style = ThorSmTheme.type.body,
        color = if (failed) ThorSmTheme.colors.danger else ThorSmTheme.colors.success,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** What a run that went through did, in the past tense, naming [subject] where it helps. */
@Composable
private fun doneText(run: ProgressRun, subject: String?): String = when (run.command) {
    RunCommand.NOW -> stringResource(R.string.progress_done_now)
    RunCommand.RESTORE -> subject?.let { stringResource(R.string.progress_done_restore_on, it) } ?: stringResource(R.string.progress_done_restore)
    RunCommand.APP_RESTORE -> subject?.let { stringResource(R.string.progress_done_restore_on, it) } ?: stringResource(R.string.progress_done_app_restore)
    RunCommand.MOVE -> stringResource(R.string.progress_done_move)
    RunCommand.EXPORT -> subject?.let { stringResource(R.string.progress_done_export_on, it) } ?: stringResource(R.string.progress_done_export)
    RunCommand.IMPORT -> stringResource(R.string.progress_done_import)
    RunCommand.APP_BACKUP -> {
        val bytes = (run.appBackupResult as? AppBackupResult.Done)?.bytes
        when {
            subject == null -> stringResource(R.string.progress_done_app_backup)
            bytes != null -> stringResource(R.string.app_backups_done_size, subject, formatBytes(bytes))
            else -> stringResource(R.string.app_backups_done, subject)
        }
    }
}

/** What a run that didn't go through didn't do, naming [subject] where it helps. */
@Composable
private fun failedText(command: RunCommand, subject: String?): String {
    val (plain, on) = when (command) {
        RunCommand.NOW -> R.string.progress_failed_now to null
        RunCommand.RESTORE -> R.string.progress_failed_restore to R.string.progress_failed_restore_on
        RunCommand.MOVE -> R.string.progress_failed_move to null
        RunCommand.EXPORT -> R.string.progress_failed_export to R.string.progress_failed_export_on
        RunCommand.IMPORT -> R.string.progress_failed_import to null
        RunCommand.APP_BACKUP -> R.string.progress_failed_app_backup to R.string.progress_failed_app_backup_on
        RunCommand.APP_RESTORE -> R.string.progress_failed_app_restore to R.string.progress_failed_restore_on
    }
    return if (subject != null && on != null) stringResource(on, subject) else stringResource(plain)
}

/** The amount done: bytes as sizes, files as a count. */
@Composable
private fun amountText(progress: RunProgress): String = when (progress.unit) {
    ProgressUnit.FILES -> pluralStringResource(
        R.plurals.progress_amount_files,
        progress.total.toInt().coerceAtLeast(0),
        progress.done.toInt(),
        progress.total.toInt(),
    )
    else -> stringResource(R.string.progress_amount, formatBytes(progress.done), formatBytes(progress.total))
}

/** "Restoring Dolphin": what runs, on [subject] when it's known. */
@Composable
fun runTitle(command: RunCommand, subject: String?): String {
    val (plain, on) = when (command) {
        RunCommand.NOW -> R.string.progress_title_now to R.string.progress_title_now_on
        RunCommand.RESTORE -> R.string.progress_title_restore to R.string.progress_title_restore_on
        RunCommand.MOVE -> R.string.progress_title_move to R.string.progress_title_move_on
        RunCommand.EXPORT -> R.string.progress_title_export to R.string.progress_title_export_on
        RunCommand.IMPORT -> R.string.progress_title_import to R.string.progress_title_import_on
        RunCommand.APP_BACKUP -> R.string.progress_title_app_backup to R.string.app_backups_running_title
        RunCommand.APP_RESTORE -> R.string.progress_title_app_restore to R.string.progress_title_app_restore_on
    }
    return if (subject != null) stringResource(on, subject) else stringResource(plain)
}

/** What the run does now, in the user's words; an app backup's phases read as they always have. */
@Composable
fun runPhaseText(command: RunCommand, progress: RunProgress?): String {
    val inner = progress?.innerPhase
    if (inner != null) {
        // An app restore's backup taken first reads as an app backup.
        val innerCommand = if (command == RunCommand.APP_RESTORE) RunCommand.APP_BACKUP else command
        val format = if (command == RunCommand.APP_RESTORE) R.string.progress_phase_app_prebackup_inner else R.string.progress_phase_prebackup_inner
        return stringResource(format, stringResource(phaseRes(innerCommand, inner)))
    }
    return stringResource(phaseRes(command, progress?.phase))
}

@StringRes
private fun phaseRes(command: RunCommand, phase: String?): Int {
    if (command == RunCommand.APP_BACKUP) APP_BACKUP_PHASES[phase]?.let { return it }
    if (command == RunCommand.APP_RESTORE) APP_RESTORE_PHASES[phase]?.let { return it }
    return PHASES[phase] ?: R.string.progress_phase_other
}

private val APP_RESTORE_PHASES = mapOf(
    "check" to R.string.progress_phase_app_check,
    "copy" to R.string.progress_phase_app_copy,
    "prebackup" to R.string.progress_phase_app_prebackup,
    "data" to R.string.progress_phase_app_data,
    "ext" to R.string.progress_phase_app_ext,
)

private val APP_BACKUP_PHASES = mapOf(
    "stop" to R.string.app_backups_phase_stop,
    "apk" to R.string.app_backups_phase_apk,
    "data" to R.string.app_backups_phase_data,
    "ext" to R.string.app_backups_phase_ext,
    "finish" to R.string.app_backups_phase_finish,
)

private val PHASES = APP_BACKUP_PHASES + mapOf(
    "scan" to R.string.progress_phase_scan,
    "pack" to R.string.progress_phase_pack,
    "compress" to R.string.progress_phase_compress,
    "check" to R.string.progress_phase_check,
    "write" to R.string.progress_phase_write,
    "prune" to R.string.progress_phase_prune,
    "copy" to R.string.progress_phase_copy,
    "unpack" to R.string.progress_phase_unpack,
    "stop" to R.string.progress_phase_stop,
    "prebackup" to R.string.progress_phase_prebackup,
    "owners" to R.string.progress_phase_owners,
    "read" to R.string.progress_phase_read,
    "rewrite" to R.string.progress_phase_rewrite,
    "install" to R.string.progress_phase_install,
    "perms" to R.string.progress_phase_perms,
    // The last line is in while ThorSM reads what the run left (an app backup's list) before it shows the end.
    RunPhases.DONE to R.string.progress_phase_finishing,
    RunPhases.FAILED to R.string.progress_phase_finishing,
)

@ThemePreviews
@Composable
private fun RunProgressCardRunningPreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.restoring) }
}

@ThemePreviews
@Composable
private fun RunProgressCardBackupPreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.backingUp) }
}

@ThemePreviews
@Composable
private fun RunProgressCardDonePreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.done) }
}

@ThemePreviews
@Composable
private fun RunProgressCardFailedPreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.failed) }
}

@ThemePreviews
@Composable
private fun RunProgressCardRefusedPreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.refused) }
}

@ThemePreviews
@Composable
private fun RunProgressCardCompactPreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.backingUp, compact = true) }
}

@LargeFontPreviews
@Composable
private fun RunProgressCardLargeFontPreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.restoring) }
}

@LargeFontPreviews
@Composable
private fun RunProgressCardFailedLargeFontPreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.failed) }
}

@SidePanelLargeFontPreviews
@Composable
private fun RunProgressCardSidePanelPreview() {
    PreviewSurface { RunProgressCard(PreviewRuns.backingUp, Modifier.width(ThorSmTheme.spacing.sidePanelWidth)) }
}
