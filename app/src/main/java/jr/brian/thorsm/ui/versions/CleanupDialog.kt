package jr.brian.thorsm.ui.versions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.CheckRow
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * After an install, once the copy-settings and start offers are answered: remove the other versions? Waits while a
 * start is being confirmed or runs ([control]), so it never sits on top of those dialogs.
 */
@Composable
fun CleanupPrompt(state: VersionsUiState, control: ControlUiState, onIntent: (VersionsIntent) -> Unit) {
    val offer = state.local.cleanup ?: return
    if (state.local.copyConf != null || state.local.startNew != null) return
    val snapshot = control.snapshot
    if (control.pendingStart != null || snapshot.busy != null || snapshot.manualRun != null || snapshot.windowRun != null) return
    CleanupDialog(
        offer = offer,
        onToggle = { onIntent(VersionsIntent.ToggleCleanup(it)) },
        onDelete = { onIntent(VersionsIntent.ConfirmCleanup) },
        onKeep = { onIntent(VersionsIntent.DismissCleanup) },
    )
}

/**
 * The other versions, newest first, each ticked or not with its size. Delete (n) removes the ticked ones; focus starts
 * on Keep, and B / Back is Keep.
 */
@Composable
fun CleanupDialog(
    offer: CleanupOffer,
    onToggle: (String) -> Unit,
    onDelete: () -> Unit,
    onKeep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = offer.tickedCount
    ThorDialog(
        title = stringResource(R.string.cleanup_title),
        confirm = DialogAction(
            stringResource(R.string.cleanup_delete, count),
            onDelete,
            ButtonKind.Danger,
            enabled = count > 0,
        ),
        dismiss = DialogAction(stringResource(R.string.action_keep), onKeep),
        onDismiss = onKeep,
        modifier = modifier,
    ) {
        DialogText(stringResource(R.string.cleanup_body, offer.installed))
        offer.items.forEach { item ->
            CheckRow(
                label = item.folder,
                checked = item.folder in offer.ticked,
                onToggle = { onToggle(item.folder) },
                detail = formatBytes(item.bytes),
                modifier = Modifier.testTag(VersionsTags.cleanup(item.folder)),
            )
        }
    }
}

private val PREVIEW_OFFER = CleanupOffer(
    installed = "8.7-16gb",
    items = listOf(CleanupItem("8.6-16gb", 98_304), CleanupItem("8.5-16gb", 94_208), CleanupItem("8.4-auto", 90_112)),
    ticked = setOf("8.6-16gb", "8.5-16gb", "8.4-auto"),
)

@ThemePreviews
@Composable
private fun CleanupDialogPreview() {
    PreviewSurface { CleanupDialog(PREVIEW_OFFER, onToggle = {}, onDelete = {}, onKeep = {}) }
}

@ThemePreviews
@Composable
private fun CleanupDialogNoneTickedPreview() {
    PreviewSurface { CleanupDialog(PREVIEW_OFFER.copy(ticked = emptySet()), onToggle = {}, onDelete = {}, onKeep = {}) }
}
