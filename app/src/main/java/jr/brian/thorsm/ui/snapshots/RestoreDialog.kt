package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.emulatorName

/**
 * Asks before [snapshot] of [emulator] is put back: when it's from and the games it holds, that the emulator is closed
 * first, that the current saves are kept in a safety snapshot first, and what is replaced. Focus starts on Cancel, and
 * B cancels, so a stray A doesn't restore. [onExport] adds Export, which changes nothing on the device (touch's way to
 * export; Select does it from the row).
 */
@Composable
fun RestoreDialog(
    emulator: SnapshotEmulator,
    snapshot: Snapshot,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onExport: (() -> Unit)? = null,
) {
    val name = emulatorName(emulator.emulator)
    ThorDialog(
        title = stringResource(R.string.snapshots_confirm_title, name),
        confirm = DialogAction(stringResource(R.string.snapshots_restore), onConfirm, ButtonKind.Danger),
        dismiss = DialogAction(stringResource(R.string.action_cancel), onCancel),
        extra = onExport?.let { DialogAction(stringResource(R.string.snapshots_export), it) },
        onDismiss = onCancel,
        focusDismiss = true,
        modifier = modifier,
    ) {
        RestoreDialogBody(emulator, snapshot, name)
    }
}

/** The confirmation's text, one short paragraph per thing to know. */
@Composable
private fun RestoreDialogBody(emulator: SnapshotEmulator, snapshot: Snapshot, name: String) {
    DialogText(stringResource(R.string.snapshots_confirm_when, takenAt(snapshot)))
    DialogText(stringResource(R.string.snapshots_confirm_games, contentsText(emulator, snapshot)))
    DialogText(stringResource(R.string.snapshots_confirm_closes, name))
    DialogText(stringResource(R.string.snapshots_confirm_safety))
    DialogText(pluralStringResource(R.plurals.snapshots_confirm_replaces, snapshot.files.toQuantity(), snapshot.files, name))
    if (snapshot.states) {
        val version = snapshot.emulatorVersion
        DialogText(
            if (version != null) {
                stringResource(R.string.snapshots_confirm_states, name, version)
            } else {
                stringResource(R.string.snapshots_confirm_states_unknown_version, name)
            },
        )
    }
}

/** The body only: a dialog draws in a window of its own, which previews leave out. */
@ThemePreviews
@Composable
private fun RestoreDialogBodyPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            RestoreDialogBody(PreviewSnapshots.emulator, PreviewSnapshots.snapshots[1], "Dolphin")
        }
    }
}

@ThemePreviews
@Composable
private fun RestoreDialogBodyStatesPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            RestoreDialogBody(PreviewSnapshots.emulator, PreviewSnapshots.snapshots[2], "Dolphin")
        }
    }
}
