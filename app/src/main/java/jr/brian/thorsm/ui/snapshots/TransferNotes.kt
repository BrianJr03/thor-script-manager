package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.formatBytes
import jr.brian.thorsm.ui.tools.shareFile

/**
 * Under the header: the running export or import, how the last import went, a failed export, and a restore SaveScript
 * refused because the save needs Copy save. A done export opens [ExportDoneDialog] instead.
 */
@Composable
fun TransferNote(state: SnapshotsUiState, onIntent: (SnapshotsIntent) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        state.exporting?.let {
            val name = emulatorTitle(state, it.emulator)
            Text(stringResource(R.string.snapshots_exporting, name, takenAt(it)), style = ThorSmTheme.type.subtitle, color = colors.accent, modifier = announced)
        }
        state.importing?.let {
            Text(stringResource(R.string.snapshots_importing, emulatorTitle(state, it)), style = ThorSmTheme.type.subtitle, color = colors.accent, modifier = announced)
        }
        (state.exportResult as? ExportResult.Failed)?.let {
            ResultLine(stringResource(R.string.snapshots_export_failed, it.reason.resolve()), failed = true) { onIntent(SnapshotsIntent.DismissExport) }
        }
        when (val result = state.importResult) {
            is ImportResult.Done -> ResultLine(stringResource(R.string.snapshots_import_done, emulatorTitle(state, result.emulator)), failed = false) {
                onIntent(SnapshotsIntent.DismissImportResult)
            }
            is ImportResult.Failed -> ResultLine(stringResource(R.string.snapshots_import_failed, result.reason.resolve()), failed = true) {
                onIntent(SnapshotsIntent.DismissImportResult)
            }
            null -> Unit
        }
        if (restoreNeedsMove(state.outcome)) {
            Text(stringResource(R.string.snapshots_restore_pc_imported), style = ThorSmTheme.type.body, color = colors.warning, modifier = announced)
        }
    }
}

/** A result in success or danger color, with Dismiss. */
@Composable
private fun ResultLine(text: String, failed: Boolean, onDismiss: () -> Unit) {
    val colors = ThorSmTheme.colors
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        Text(text, style = ThorSmTheme.type.body, color = if (failed) colors.danger else colors.success)
        ThorButton(stringResource(R.string.action_dismiss), onDismiss)
    }
}

/**
 * Says where the export went (Download/SaveScript-export, its name and size) and how to move it, with Share when the
 * app can read the file. Focus starts on Share; B or Close closes it, and focus goes back to the snapshot row.
 */
@Composable
fun ExportDoneDialog(result: ExportResult.Done, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var shareFailed by remember(result) { mutableStateOf(false) }
    val title = stringResource(R.string.snapshots_export_share_title)
    val file = result.file
    val close = DialogAction(stringResource(R.string.action_close), onClose)
    ThorDialog(
        title = stringResource(R.string.snapshots_export_done_title),
        confirm = file?.let {
            DialogAction(stringResource(R.string.action_share), { shareFailed = !shareFile(context, it, MIME_TAR, title) }, ButtonKind.Primary)
        } ?: close,
        dismiss = close.takeIf { file != null },
        onDismiss = onClose,
        modifier = modifier,
    ) {
        ExportDoneBody(result, shareFailed)
    }
}

@Composable
private fun ExportDoneBody(result: ExportResult.Done, shareFailed: Boolean) {
    val colors = ThorSmTheme.colors
    val folder = stringResource(R.string.snapshots_export_folder)
    DialogText(stringResource(R.string.snapshots_export_done_where, folder))
    Text(result.name, style = ThorSmTheme.type.mono, color = colors.textPrimary)
    Text(formatBytes(result.bytes), style = ThorSmTheme.type.label, color = colors.textSecondary)
    DialogText(stringResource(R.string.snapshots_export_done_next))
    if (shareFailed) Text(stringResource(R.string.snapshots_export_share_failed, folder), style = ThorSmTheme.type.body, color = colors.danger)
}

private const val MIME_TAR = "application/x-tar"

/** The body only: a dialog draws in a window of its own, which previews leave out. */
@ThemePreviews
@Composable
private fun ExportDoneBodyPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            ExportDoneBody(ExportResult.Done("/sdcard/Download/SaveScript-export/dolphin_2026-12-09_222144.savescript.tar", 28_650_000, null), shareFailed = true)
        }
    }
}

@ThemePreviews
@Composable
private fun TransferNotesPreview() {
    PreviewSurface {
        TransferNote(
            PreviewImport.state.copy(
                emulators = PreviewSnapshots.emulators,
                exporting = PreviewSnapshots.snapshots[1],
                importResult = ImportResult.Done("dolphin", "2026-11-28_201000-imported"),
                exportResult = ExportResult.Failed(UiText.Res(R.string.snapshots_transfer_error_no_space)),
            ),
            onIntent = {},
        )
    }
}
