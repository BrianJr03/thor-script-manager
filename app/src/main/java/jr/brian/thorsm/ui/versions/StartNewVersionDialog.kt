package jr.brian.thorsm.ui.versions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.domain.NotRunningYet
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.components.notRunningYetMessage
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews

/**
 * After an install, once the copy-settings offer (if any) is answered: the new version isn't running yet. Start runs
 * through [onControl] in the Start mode from Settings, so the Replace warning, AynRamScript's window and the outcome
 * follow as for any start; Later leaves the old version as it is. Either way the offer to remove old versions comes next.
 */
@Composable
fun StartNewVersionPrompt(state: VersionsUiState, onIntent: (VersionsIntent) -> Unit, onControl: (ControlIntent) -> Unit) {
    val offer = state.local.startNew ?: return
    if (state.local.copyConf != null) return
    StartNewVersionDialog(
        notice = offer,
        onStart = {
            onIntent(VersionsIntent.DismissStartNew(started = true))
            onControl(ControlIntent.Run(offer.folder, offer.start))
        },
        onLater = { onIntent(VersionsIntent.DismissStartNew(started = false)) },
    )
}

/** Start [NotRunningYet.folder] now, or Later. Focus starts on Start; B / Back is Later. */
@Composable
fun StartNewVersionDialog(notice: NotRunningYet, onStart: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    ThorDialog(
        title = stringResource(R.string.start_new_title, notice.folder),
        confirm = DialogAction(stringResource(R.string.start_new_confirm, notice.folder), onStart, ButtonKind.Primary),
        dismiss = DialogAction(stringResource(R.string.action_later), onLater),
        onDismiss = onLater,
        modifier = modifier,
    ) {
        DialogText(notRunningYetMessage(notice))
    }
}

private val PREVIEW_NOTICE = NotRunningYet("8.6-16gb", "8.6", "8.5-16gb", activeRuns = true, AynRamScriptCommands.START_PLUS)

@ThemePreviews
@Composable
private fun StartNewVersionDialogPreview() {
    PreviewSurface { StartNewVersionDialog(PREVIEW_NOTICE, onStart = {}, onLater = {}) }
}

@ThemePreviews
@Composable
private fun StartNewVersionDialogNothingActivePreview() {
    PreviewSurface { StartNewVersionDialog(PREVIEW_NOTICE.copy(activeFolder = null), onStart = {}, onLater = {}) }
}
