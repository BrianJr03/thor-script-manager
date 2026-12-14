package jr.brian.thorsm.ui.snapshots

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.R
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.ui.apps.backupTime
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.progress.PreviewRuns
import jr.brian.thorsm.ui.progress.RunProgressCard
import jr.brian.thorsm.ui.theme.BottomScreenPreviews
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.PackageIcon
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * The bottom screen for an app in the snapshot browser: on the emulators step the focused app's backups at a glance;
 * on its backups, its icon and name, then the focused backup's details, the private data note and how to put it back.
 */
@Composable
internal fun AppPanelBody(state: SnapshotsPanelState, app: SnapshotApp, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    if (state.step != SnapshotsStep.APP_BACKUPS) {
        Text(stringResource(R.string.snapshots_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        AppSnapshotsSummary(app, modifier)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        PackageIcon(app.packageName, app.installed)
        Text(stringResource(R.string.app_snapshots_title, app.name), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
    }
    val backup = state.appBackup
    if (backup == null) {
        Text(stringResource(R.string.app_snapshots_panel_empty), style = ThorSmTheme.type.body, color = colors.textSecondary)
        return
    }
    AppBackupDetails(app, backup, modifier)
    Text(stringResource(R.string.app_backups_private_note), style = ThorSmTheme.type.body, color = colors.warning)
    Text(stringResource(R.string.snapshots_panel_hint), style = ThorSmTheme.type.body, color = colors.textSecondary)
}

/** An app's backups at a glance: its name, package, the version installed now, how many backups, newest, oldest, size. */
@Composable
fun AppSnapshotsSummary(app: SnapshotApp, modifier: Modifier = Modifier) {
    InfoCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            PackageIcon(app.packageName, app.installed)
            AppNameText(app, ThorSmTheme.type.subtitle, maxLines = 2)
        }
        if (!app.installed) NotInstalledPill()
        InfoRow(stringResource(R.string.app_snapshots_detail_package), app.packageName, valueStyle = ThorSmTheme.type.mono)
        InfoRow(stringResource(R.string.app_snapshots_detail_installed_version), installedText(app))
        InfoRow(stringResource(R.string.app_snapshots_detail_count), app.backups.size.toString())
        InfoRow(stringResource(R.string.snapshots_detail_newest), app.newest?.let { backupTime(it) } ?: stringResource(R.string.value_unknown))
        InfoRow(stringResource(R.string.snapshots_detail_oldest), app.oldest?.let { backupTime(it) } ?: stringResource(R.string.value_unknown))
        InfoRow(stringResource(R.string.snapshots_detail_total), formatBytes(app.bytes))
    }
}

/** One app backup's details: when, its version and the one installed now, its size, the package and its id. */
@Composable
fun AppBackupDetails(app: SnapshotApp, backup: AppBackup, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    InfoCard(modifier, focusable = false) {
        Text(backupTime(backup), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        if (!app.installed) NotInstalledPill()
        InfoRow(stringResource(R.string.app_snapshots_detail_backup_version), backupVersion(backup))
        InfoRow(
            stringResource(R.string.app_snapshots_detail_installed_now),
            installedText(app),
            valueColor = if (app.installed) colors.textPrimary else colors.warning,
        )
        InfoRow(stringResource(R.string.games_detail_size), formatBytes(backup.bytes))
        InfoRow(stringResource(R.string.app_snapshots_detail_package), app.packageName, valueStyle = ThorSmTheme.type.mono)
        InfoRow(stringResource(R.string.games_detail_key), backup.id, valueStyle = ThorSmTheme.type.mono, valueColor = colors.textSecondary)
    }
}

/** The version installed now, Unknown when it has none, or Not installed. */
@Composable
private fun installedText(app: SnapshotApp): String = when {
    !app.installed -> stringResource(R.string.app_snapshots_not_installed)
    else -> app.installedVersion ?: stringResource(R.string.value_unknown)
}

@BottomScreenPreviews
@Composable
private fun AppPanelSummaryPreview() {
    PreviewSurface {
        SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.EMULATORS, emulator = null, focused = null, app = PreviewAppSnapshots.gameHub))
    }
}

@BottomScreenPreviews
@Composable
private fun AppPanelBackupPreview() {
    PreviewSurface {
        val app = PreviewAppSnapshots.gone
        SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.APP_BACKUPS, emulator = null, focused = null, app = app, appBackup = app.backups.first()))
    }
}

@BottomScreenPreviews
@Composable
private fun AppPanelRestoringPreview() {
    PreviewSurface {
        val app = PreviewAppSnapshots.gameHub
        SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.APP_BACKUPS, emulator = null, focused = null, app = app, appBackup = app.backups[1])) {
            RunProgressCard(PreviewRuns.restoringApp, it)
        }
    }
}

/** The bottom screen's size at twice the font size, light and dark. */
@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 620, heightDp = 540, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 620, heightDp = 540, fontScale = 2f)
private annotation class BottomScreenLargeFontPreviews

@BottomScreenLargeFontPreviews
@Composable
private fun AppPanelLargeFontPreview() {
    PreviewSurface {
        val app = PreviewAppSnapshots.settings
        SnapshotsPanel(SnapshotsPanelState(SnapshotsStep.APP_BACKUPS, emulator = null, focused = null, app = app, appBackup = app.backups.first()))
    }
}

@ThemePreviews
@Composable
private fun AppBackupDetailsPreview() {
    PreviewSurface { AppBackupDetails(PreviewAppSnapshots.gameHub, PreviewAppSnapshots.gameHub.backups.first()) }
}
