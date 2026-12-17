package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotReason
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.progress.PreviewRuns
import jr.brian.thorsm.ui.progress.RunProgressCard
import jr.brian.thorsm.ui.theme.BottomScreenPreviews
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.EmulatorIcon
import jr.brian.thorsm.ui.tools.emulatorName
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * The bottom screen while the snapshot browser is open on the top screen: a long run's progress on top ([progress],
 * the shared progress card), then the focused emulator's snapshots at a glance, or the focused snapshot's details and
 * how to put it back.
 */
@Composable
fun SnapshotsPanel(state: SnapshotsPanelState, modifier: Modifier = Modifier, progress: @Composable (Modifier) -> Unit = {}) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val emulator = state.emulator
    val details = Modifier.fillMaxWidth().widthIn(max = spacing.explanationWidth)
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        progress(details)
        val import = state.import
        if (import != null) {
            Text(stringResource(R.string.snapshots_import_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            ImportPanelBody(import, details)
            return@Column
        }
        val app = state.app
        if (app != null) {
            AppPanelBody(state, app, details)
            return@Column
        }
        PanelTitle(state)
        val focused = state.focused
        when {
            emulator == null -> PanelNote(stringResource(R.string.snapshots_panel_pick))
            state.step == SnapshotsStep.EMULATORS -> EmulatorSummary(emulator, details)
            focused == null -> PanelNote(stringResource(R.string.snapshots_panel_empty))
            else -> {
                SnapshotDetails(
                    emulator, focused, details,
                    copyable = state.copyable && CopyFlow.start(emulator, focused.id) != null,
                    exportable = state.exportable,
                )
                Text(stringResource(R.string.snapshots_panel_hint), style = ThorSmTheme.type.body, color = colors.textSecondary)
            }
        }
    }
}

/** "Snapshots", or the emulator's icon and "Dolphin snapshots" once one is open. */
@Composable
private fun PanelTitle(state: SnapshotsPanelState) {
    val emulator = state.emulator?.takeIf { state.step == SnapshotsStep.SNAPSHOTS }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        emulator?.let { EmulatorIcon(it.emulator) }
        Text(
            emulator?.let { stringResource(R.string.snapshots_emulator_title, emulatorName(it.emulator)) } ?: stringResource(R.string.snapshots_title),
            style = ThorSmTheme.type.subtitle,
            color = ThorSmTheme.colors.textPrimary,
        )
    }
}

@Composable
private fun PanelNote(text: String) {
    Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
}

/** An emulator's snapshots at a glance: how many, the newest and oldest, and their size together. */
@Composable
fun EmulatorSummary(emulator: SnapshotEmulator, modifier: Modifier = Modifier) {
    InfoCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            EmulatorIcon(emulator.emulator)
            Text(emulatorName(emulator.emulator), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        }
        InfoRow(stringResource(R.string.snapshots_detail_count), emulator.snapshots.size.toString())
        InfoRow(stringResource(R.string.snapshots_detail_newest), takenAt(emulator.newest))
        InfoRow(stringResource(R.string.snapshots_detail_oldest), takenAt(emulator.oldest))
        InfoRow(stringResource(R.string.snapshots_detail_total), formatBytes(emulator.bytes))
    }
}

/** One snapshot's details: when and why it was taken, its size, files, the emulator's version, states, games and id. */
@Composable
fun SnapshotDetails(
    emulator: SnapshotEmulator,
    snapshot: Snapshot,
    modifier: Modifier = Modifier,
    copyable: Boolean = false,
    exportable: Boolean = false,
) {
    val colors = ThorSmTheme.colors
    InfoCard(modifier) {
        Text(takenAt(snapshot), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        SnapshotBadges(snapshot)
        InfoRow(stringResource(R.string.snapshots_detail_why), reasonText(emulator, snapshot))
        InfoRow(stringResource(R.string.games_detail_size), formatBytes(snapshot.bytes))
        InfoRow(stringResource(R.string.snapshots_detail_files), snapshot.files.toString())
        InfoRow(stringResource(R.string.snapshots_detail_version), snapshot.emulatorVersion ?: stringResource(R.string.value_unknown))
        InfoRow(
            stringResource(R.string.snapshots_detail_states),
            stringResource(if (snapshot.states) R.string.snapshots_states_included else R.string.snapshots_states_left_out),
        )
        InfoRow(stringResource(R.string.snapshots_detail_games), contentsText(emulator, snapshot))
        InfoRow(stringResource(R.string.games_detail_key), snapshot.id, valueStyle = ThorSmTheme.type.mono, valueColor = colors.textSecondary)
        if (copyable) Text(stringResource(R.string.copy_save_details_hint), style = ThorSmTheme.type.caption, color = colors.textSecondary)
        if (exportable) Text(stringResource(R.string.snapshots_export_details_hint), style = ThorSmTheme.type.caption, color = colors.textSecondary)
    }
}

/** Import on the bottom screen: the focused file's details, or on the review what Import does and how to start it. */
@Composable
private fun ImportPanelBody(panel: ImportPanel, modifier: Modifier = Modifier) {
    when (panel) {
        ImportPanel.Reviewing -> {
            PanelNote(stringResource(R.string.snapshots_import_note))
            PanelNote(stringResource(R.string.snapshots_import_panel_review))
        }
        is ImportPanel.FileFocused -> panel.file?.let { ImportFileDetails(it, modifier) } ?: PanelNote(stringResource(R.string.snapshots_import_panel_pick))
    }
}

/** An export file's name, folder, size, date and the emulator its name starts with. */
@Composable
fun ImportFileDetails(file: ImportFile, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    InfoCard(modifier, focusable = false) {
        InfoRow(stringResource(R.string.snapshots_import_detail_file), file.name, valueStyle = ThorSmTheme.type.mono)
        InfoRow(stringResource(R.string.snapshots_import_detail_folder), importFolderName(file))
        InfoRow(stringResource(R.string.games_detail_size), formatBytes(file.bytes))
        InfoRow(stringResource(R.string.snapshots_import_detail_modified), importFileDate(file))
        InfoRow(
            stringResource(R.string.snapshots_import_detail_emulator),
            exportFileEmulator(file.name) ?: stringResource(R.string.value_unknown),
            valueColor = colors.textSecondary,
        )
    }
}

/** Why it was taken, in the user's words; Unknown when the header didn't say. */
@Composable
private fun reasonText(emulator: SnapshotEmulator, snapshot: Snapshot): String {
    val name = emulatorName(emulator.emulator)
    return when {
        snapshot.imported -> stringResource(R.string.snapshots_reason_imported)
        snapshot.preRestore -> stringResource(R.string.snapshots_reason_prerestore)
        snapshot.preMove -> stringResource(R.string.snapshots_reason_premove)
        snapshot.preSync -> stringResource(R.string.snapshots_reason_presync)
        snapshot.reason == SnapshotReason.MANUAL -> stringResource(R.string.snapshots_reason_manual)
        snapshot.reason == SnapshotReason.CLOSE -> stringResource(R.string.snapshots_reason_close, name)
        snapshot.reason == SnapshotReason.INTERVAL -> stringResource(R.string.snapshots_reason_interval, name)
        else -> stringResource(R.string.value_unknown)
    }
}

@BottomScreenPreviews
@Composable
private fun SnapshotsPanelSnapshotPreview() {
    PreviewSurface {
        SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.SNAPSHOTS, PreviewSnapshots.emulator, PreviewSnapshots.snapshots[1]))
    }
}

@BottomScreenPreviews
@Composable
private fun SnapshotsPanelEmulatorPreview() {
    PreviewSurface {
        SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.EMULATORS, PreviewSnapshots.emulator, focused = null))
    }
}

@BottomScreenPreviews
@Composable
private fun SnapshotsPanelRestoringPreview() {
    PreviewSurface {
        SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.SNAPSHOTS, PreviewSnapshots.emulator, PreviewSnapshots.snapshots[1])) {
            RunProgressCard(PreviewRuns.restoring, it)
        }
    }
}

@BottomScreenPreviews
@Composable
private fun SnapshotsPanelPickPreview() {
    PreviewSurface { SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.EMULATORS, emulator = null, focused = null)) }
}

@ThemePreviews
@Composable
private fun SnapshotDetailsPreRestorePreview() {
    PreviewSurface { SnapshotDetails(PreviewSnapshots.emulator, PreviewSnapshots.snapshots[0]) }
}

@BottomScreenPreviews
@Composable
private fun SnapshotsPanelImportFilePreview() {
    PreviewSurface {
        SnapshotsPanel(
            SnapshotsPanelState(SnapshotsStep.EMULATORS, emulator = null, focused = null, import = ImportPanel.FileFocused(PreviewImport.files.first())),
        )
    }
}

@BottomScreenPreviews
@Composable
private fun SnapshotsPanelImportReviewPreview() {
    PreviewSurface { SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.EMULATORS, emulator = null, focused = null, import = ImportPanel.Reviewing)) }
}

@ThemePreviews
@Composable
private fun SnapshotDetailsImportedPreview() {
    PreviewSurface { SnapshotDetails(PreviewSnapshots.emulator, PreviewSnapshots.snapshots.last(), exportable = true) }
}
