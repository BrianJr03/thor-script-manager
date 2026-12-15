package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.ui.apps.backupTime
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.PackageIcon
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * A backed-up app in the browser: its icon and name over how many backups it has and when the newest was made, and
 * Not installed when it's gone from this device. A or a tap opens its backups; Left goes back to the rail.
 */
@Composable
fun AppSnapshotsRow(
    app: SnapshotApp,
    onOpen: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    val requester = focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier
    BrowserRow(onOpen, onFocused, onLeaveLeft, tall = true, modifier.then(requester)) {
        PackageIcon(app.packageName, app.installed)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xxs)) {
            AppNameText(app, ThorSmTheme.type.subtitle, maxLines = 2)
            Text(
                pluralStringResource(R.plurals.app_snapshots_row, app.backups.size, app.backups.size, newestText(app)),
                style = ThorSmTheme.type.caption,
                color = colors.textSecondary,
            )
        }
        if (!app.installed) NotInstalledPill(Modifier.pillInRow())
        // Decorative: the row opens a list, which its title says.
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary)
    }
}

/**
 * One app backup: when it was made, Not installed when the app is gone, and its size. With [twoLines] (no bottom
 * screen for the details) a second line gives the backup's version and the one installed now. A or a tap asks to
 * restore it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppBackupSnapshotRow(
    app: SnapshotApp,
    backup: AppBackup,
    twoLines: Boolean,
    onRestore: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val requester = focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier
    BrowserRow(onRestore, onFocused, onLeaveLeft, tall = twoLines, modifier.then(requester)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xxs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(backupTime(backup), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
                if (!app.installed) NotInstalledPill()
            }
            if (twoLines) {
                Text(
                    backupVersions(app, backup),
                    style = ThorSmTheme.type.caption,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(formatBytes(backup.bytes), style = ThorSmTheme.type.label, color = colors.textSecondary)
    }
}

/** The app's name, or its package in monospace when ThorSM can't see a name. */
@Composable
fun AppNameText(app: SnapshotApp, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1) {
    val shown = if (app.named) style else style.copy(fontFamily = ThorSmTheme.type.mono.fontFamily)
    Text(app.name, modifier, style = shown, color = ThorSmTheme.colors.textPrimary, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** "Not installed", in the warning color. */
@Composable
fun NotInstalledPill(modifier: Modifier = Modifier) {
    StatusPill(stringResource(R.string.app_snapshots_not_installed), ThorSmTheme.colors.warning, modifier)
}

/** When [app]'s newest backup was made. */
@Composable
private fun newestText(app: SnapshotApp): String = app.newest?.let { backupTime(it) } ?: stringResource(R.string.value_unknown)

/** "Version 5.1.2 · Installed now 5.2.0", or "· Not installed". */
@Composable
fun backupVersions(app: SnapshotApp, backup: AppBackup): String {
    val version = backupVersion(backup)
    return if (app.installed) {
        stringResource(R.string.app_snapshots_row_installed, version, app.installedVersion ?: stringResource(R.string.value_unknown))
    } else {
        stringResource(R.string.app_snapshots_row_not_installed, version)
    }
}

/** [backup]'s version name; Unknown when SaveScript didn't say. */
@Composable
fun backupVersion(backup: AppBackup): String = backup.versionName ?: stringResource(R.string.value_unknown)

/** Sample app backups for @Preview functions only. */
internal object PreviewAppSnapshots {
    private const val NOW_S = 1_796_874_045L
    private const val DAY_S = 86_400L
    private const val MB = 1_048_576L

    private val gameHubBackups = listOf(
        AppBackup("gamehub.lite", "2026-12-13_101500", NOW_S, 1_240 * MB, "5.1.2"),
        AppBackup("gamehub.lite", "2026-12-09_222144", NOW_S - 4 * DAY_S, 1_180 * MB, "5.0.9"),
    )

    val gameHub = SnapshotApp("gamehub.lite", gameHubBackups, installed = true, label = "GameHub Lite", installedVersion = "5.1.2")

    /** Gone from this device: no name, so it shows its package. */
    val gone = SnapshotApp(
        "com.example.oldlauncher",
        listOf(AppBackup("com.example.oldlauncher", "2026-11-30_090000", NOW_S - 14 * DAY_S, 48 * MB, null)),
    )

    val settings = SnapshotApp(
        "com.android.settings",
        listOf(AppBackup("com.android.settings", "2026-12-12_080000", NOW_S - DAY_S, 12 * MB, "14")),
        installed = true,
        label = "Settings",
        installedVersion = "15",
    )

    val apps = listOf(gameHub, settings, gone)
}

@ThemePreviews
@Composable
private fun AppSnapshotRowsPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
            PreviewAppSnapshots.apps.forEach { AppSnapshotsRow(it, onOpen = {}, onFocused = {}, onLeaveLeft = {}) }
            PreviewAppSnapshots.gameHub.backups.forEachIndexed { i, backup ->
                AppBackupSnapshotRow(PreviewAppSnapshots.gameHub, backup, twoLines = i == 0, onRestore = {}, onFocused = {}, onLeaveLeft = {})
            }
            AppBackupSnapshotRow(
                PreviewAppSnapshots.gone, PreviewAppSnapshots.gone.backups.first(), twoLines = true, onRestore = {}, onFocused = {}, onLeaveLeft = {},
            )
        }
    }
}
