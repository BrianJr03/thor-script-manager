package jr.brian.thorsm.ui.apps

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Opens the app backup picker, with what it backs up, the private-data note, how many apps have a backup, and the
 * backup running now. Shown in Active and in Tools for a script that backs up apps, next to the Snapshots card. A
 * version without the app commands says to update instead.
 */
@Composable
fun AppBackupsCard(
    state: AppBackupsUiState,
    scriptName: String,
    enabled: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    openButton: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    ControlsCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.app_backups_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.app_backups_card_body, scriptName), style = body, color = colors.textSecondary)
        Text(stringResource(R.string.app_backups_private_note), style = body, color = colors.warning)
        if (state.supported == false) {
            Text(stringResource(R.string.app_backups_needs_update, scriptName), style = body, color = colors.textSecondary)
        } else {
            Text(appBackupsSummary(state), style = body, color = colors.textSecondary)
        }
        ThorButton(
            stringResource(R.string.app_backups_open), onOpen, Modifier.testTag(AppBackupsTags.OPEN),
            kind = ButtonKind.Primary, enabled = enabled && state.supported == true, focusRequester = openButton,
        )
    }
}

/** "Backing up GameHub Lite: 34%", "3 apps backed up.", no backups yet, or not listed yet. */
@Composable
private fun appBackupsSummary(state: AppBackupsUiState): String {
    val run = state.run
    return when {
        run != null && run.running -> stringResource(
            R.string.app_backups_card_running,
            state.runRow?.label ?: run.shownSubject.orEmpty(),
            ((run.progress?.fraction ?: 0f) * PERCENT).toInt(),
        )
        !state.listed -> stringResource(R.string.app_backups_card_not_listed)
        state.backedUp == 0 -> stringResource(R.string.app_backups_card_none)
        else -> pluralStringResource(R.plurals.app_backups_card_summary, state.backedUp, state.backedUp)
    }
}

private const val PERCENT = 100

@ThemePreviews
@Composable
private fun AppBackupsCardPreview() {
    PreviewSurface { AppBackupsCard(PreviewAppBackups.state(open = false), "SaveScript", enabled = true, onOpen = {}) }
}

@ThemePreviews
@Composable
private fun AppBackupsCardRunningPreview() {
    PreviewSurface {
        AppBackupsCard(PreviewAppBackups.state(open = false).copy(run = PreviewAppBackups.running), "SaveScript", enabled = true, onOpen = {})
    }
}

@ThemePreviews
@Composable
private fun AppBackupsCardNeedsUpdatePreview() {
    PreviewSurface { AppBackupsCard(AppBackupsUiState(available = true, supported = false), "SaveScript", enabled = true, onOpen = {}) }
}
