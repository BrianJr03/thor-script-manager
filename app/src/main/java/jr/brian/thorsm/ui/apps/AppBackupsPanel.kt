package jr.brian.thorsm.ui.apps

import android.content.res.Configuration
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
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.performance.SizeBar
import jr.brian.thorsm.ui.progress.RunCardUiState
import jr.brian.thorsm.ui.progress.RunProgressCard
import jr.brian.thorsm.ui.theme.BottomScreenPreviews
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.AppIcon
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * The bottom screen while the app backup picker is open on the top screen: the running backup ([progress], the shared
 * progress card), then the focused app's details (its package, version, installer, its size per part with bars, and
 * its last backup), and for an app with game installs inside, that they're left out unless the confirmation keeps them.
 */
@Composable
fun AppBackupsPanel(state: AppBackupsPanelState, modifier: Modifier = Modifier, progress: @Composable (Modifier) -> Unit = {}) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val details = Modifier.fillMaxWidth().widthIn(max = spacing.explanationWidth)
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(stringResource(R.string.app_backups_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        progress(details)
        val row = state.row
        if (row == null) {
            Text(stringResource(R.string.app_backups_panel_pick), style = ThorSmTheme.type.body, color = colors.textSecondary)
            return@Column
        }
        AppDetails(row, details)
        if (state.gameFiles) {
            Text(stringResource(R.string.app_backups_panel_games), style = ThorSmTheme.type.body, color = colors.textSecondary)
        }
        val block = row.app.block
        Text(
            block?.let { blockText(it) } ?: stringResource(R.string.app_backups_panel_hint),
            style = ThorSmTheme.type.body,
            color = if (block != null) colors.warning else colors.textSecondary,
        )
    }
}

/** One app's details: icon and name, package, version, installer, size per part, total and last backup. */
@Composable
fun AppDetails(row: AppRow, modifier: Modifier = Modifier) {
    val app = row.app
    val unknown = stringResource(R.string.value_unknown)
    val largest = listOfNotNull(app.apkBytes, app.dataBytes).maxOrNull()?.coerceAtLeast(1L) ?: 1L
    InfoCard(modifier, focusable = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            AppIcon(row.packageName)
            Text(row.label, style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.textPrimary)
        }
        InfoRow(stringResource(R.string.app_backups_detail_package), row.packageName, valueStyle = ThorSmTheme.type.mono)
        InfoRow(stringResource(R.string.app_backups_detail_version), app.versionName ?: unknown)
        InfoRow(stringResource(R.string.app_backups_detail_installer), app.installer ?: stringResource(R.string.app_backups_installer_none))
        SizePart(stringResource(R.string.app_backups_detail_apk), app.apkBytes, largest)
        SizePart(stringResource(R.string.app_backups_detail_data), app.dataBytes, largest)
        app.cacheBytes?.takeIf { it > 0 }?.let { InfoRow(stringResource(R.string.app_backups_detail_cache), formatBytes(it)) }
        InfoRow(stringResource(R.string.app_backups_detail_total), formatBytes(app.bytes))
        Text(stringResource(R.string.app_backups_detail_ext_note), style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textSecondary)
        InfoRow(
            stringResource(R.string.app_backups_detail_last),
            row.lastBackup?.let { backupTime(it) } ?: stringResource(R.string.app_backups_detail_never),
        )
    }
}

/** A part of the app's size: its label and size, and a bar of it next to the largest part. */
@Composable
private fun SizePart(label: String, bytes: Long?, largest: Long) {
    InfoRow(label, bytes?.let { formatBytes(it) } ?: stringResource(R.string.value_unknown))
    bytes?.let { SizeBar(it.toFloat() / largest) }
}

@BottomScreenPreviews
@Composable
private fun AppBackupsPanelPreview() {
    PreviewSurface { AppBackupsPanel(AppBackupsPanelState(PreviewAppBackups.gameHubRow, gameFiles = true)) }
}

@BottomScreenPreviews
@Composable
private fun AppBackupsPanelRunningPreview() {
    PreviewSurface {
        AppBackupsPanel(AppBackupsPanelState(PreviewAppBackups.rows[0], gameFiles = false)) { RunProgressCard(RunCardUiState(PreviewAppBackups.running, "GameHub Lite"), it) }
    }
}

@BottomScreenPreviews
@Composable
private fun AppBackupsPanelBlockedPreview() {
    PreviewSurface { AppBackupsPanel(AppBackupsPanelState(PreviewAppBackups.rows[2], gameFiles = false)) }
}

/** The bottom screen's size at twice the font size, light and dark. */
@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 620, heightDp = 540, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 620, heightDp = 540, fontScale = 2f)
private annotation class BottomScreenLargeFontPreviews

@BottomScreenLargeFontPreviews
@Composable
private fun AppBackupsPanelLargeFontPreview() {
    PreviewSurface {
        AppBackupsPanel(AppBackupsPanelState(PreviewAppBackups.gameHubRow, gameFiles = true)) { RunProgressCard(RunCardUiState(PreviewAppBackups.running, "GameHub Lite"), it) }
    }
}

@BottomScreenPreviews
@Composable
private fun AppBackupsPanelPickPreview() {
    PreviewSurface { AppBackupsPanel(AppBackupsPanelState(row = null, gameFiles = false)) }
}
