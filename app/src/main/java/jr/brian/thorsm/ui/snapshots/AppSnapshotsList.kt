package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.ui.apps.backupTime
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.ListEntryFocusEffect
import jr.brian.thorsm.ui.tools.LocalDetailsOnBottomScreen
import jr.brian.thorsm.ui.tools.PackageIcon
import jr.brian.thorsm.ui.tools.rememberListEntryFocus

/** The emulators step shows the Apps label and rows: the script has app backups and there is something to say. */
internal fun SnapshotsUiState.showsApps(): Boolean =
    appsAvailable && listed && (apps.isNotEmpty() || emulators.isNotEmpty() || !appsSupported)

/**
 * After the emulators: the Apps label, then one row per backed-up app (A to Z), or why there are none. [requesters]
 * hold each app row's focus by [appFocusKey]; [firstRow] goes on the first app row when there are no emulators.
 */
internal fun LazyListScope.appRows(
    state: SnapshotsUiState,
    scriptName: String,
    requesters: MutableMap<String, FocusRequester>,
    firstRow: FocusRequester?,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
) {
    if (!state.showsApps()) return
    item(key = APPS_LABEL) { AppsLabel(state, scriptName) }
    items(state.apps, key = { appFocusKey(it.packageName) }) { app ->
        val first = firstRow?.takeIf { app == state.apps.first() }
        AppSnapshotsRow(
            app = app,
            onOpen = { onIntent(SnapshotsIntent.SelectApp(app.packageName)) },
            onFocused = { onIntent(SnapshotsIntent.FocusApp(app.packageName)) },
            onLeaveLeft = onLeaveLeft,
            modifier = Modifier
                .testTag(SnapshotsTags.app(app.packageName))
                .then(first?.let { Modifier.focusRequester(it) } ?: Modifier),
            focusRequester = requesters.getOrPut(appFocusKey(app.packageName)) { FocusRequester() },
        )
    }
}

/** "Apps", then why none show: an older version, or no backups yet. Not focusable. */
@Composable
private fun AppsLabel(state: SnapshotsUiState, scriptName: String) {
    val colors = ThorSmTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        Text(stringResource(R.string.app_snapshots_apps), style = ThorSmTheme.type.label, color = colors.textSecondary)
        val note = when {
            !state.appsSupported -> stringResource(R.string.app_backups_needs_update, scriptName)
            state.apps.isEmpty() -> stringResource(R.string.app_snapshots_none)
            else -> null
        }
        note?.let { Text(it, style = ThorSmTheme.type.caption, color = colors.textSecondary) }
    }
}

/** One app's backups: its header, the notes, then its backups, newest first and focused first. */
@Composable
internal fun AppBackupsList(
    state: SnapshotsUiState,
    app: SnapshotApp,
    scriptName: String,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val twoLines = !LocalDetailsOnBottomScreen.current
    val entry = rememberListEntryFocus()
    ListEntryFocusEffect(entry, hasRows = app.backups.isNotEmpty(), logTag = TAG)
    LazyColumn(state = rememberLazyListState(), modifier = modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        item(key = HEADER) {
            PaneHeader(
                title = { AppTitle(app, state.appKeep) },
                state = state,
                onIntent = onIntent,
                closeLabel = stringResource(R.string.snapshots_all),
                onClose = { onIntent(SnapshotsIntent.Back) },
                closeButton = entry,
                closeTag = SnapshotsTags.ALL_SNAPSHOTS,
            )
        }
        item(key = NOTES) { SnapshotsNotes(state, scriptName, onIntent) }
        items(app.backups, key = { it.id }) { backup ->
            AppBackupSnapshotRow(
                app = app,
                backup = backup,
                twoLines = twoLines,
                onRestore = { onIntent(SnapshotsIntent.AskAppRestore(backup.id)) },
                onFocused = { onIntent(SnapshotsIntent.FocusAppBackup(backup.id)) },
                onLeaveLeft = onLeaveLeft,
                modifier = Modifier.testTag(SnapshotsTags.appBackup(backup.id)),
                focusRequester = entry.firstRow.takeIf { backup == app.backups.first() },
            )
        }
        item(key = LIST_END) { Spacer(Modifier.height(ThorSmTheme.spacing.xs)) }
    }
}

/** The app's icon, "GameHub Lite backups", how many and how many are kept. */
@Composable
private fun AppTitle(app: SnapshotApp, keep: Int?) {
    val count = pluralStringResource(R.plurals.app_snapshots_count, app.backups.size, app.backups.size)
    val subtitle = keep?.let { stringResource(R.string.app_snapshots_subtitle, count, pluralStringResource(R.plurals.app_snapshots_keep, it, it)) } ?: count
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        PackageIcon(app.packageName, app.installed)
        SectionHeader(stringResource(R.string.app_snapshots_title, app.name), compact = true, subtitle = subtitle)
    }
}

/** "Restoring GameHub Lite from Dec 9…", and that the app is closed and backed up first. */
@Composable
internal fun AppRestoringNote(state: SnapshotsUiState, backup: AppBackup) {
    val colors = ThorSmTheme.colors
    val name = state.apps.firstOrNull { it.packageName == backup.packageName }?.name ?: backup.packageName
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text(stringResource(R.string.app_restoring, name, backupTime(backup)), style = ThorSmTheme.type.subtitle, color = colors.accent)
        Text(stringResource(R.string.app_restoring_body, name), style = ThorSmTheme.type.body, color = colors.textSecondary)
    }
}

private const val TAG = "AppSnapshotsList"

/** The Apps label's list key; ids never hold a NUL. */
private const val APPS_LABEL = "\u0000apps"

// List keys of the items that are not rows; ids never hold a NUL, so they cannot clash.
private const val HEADER = "\u0000header"
private const val NOTES = "\u0000notes"
private const val LIST_END = "\u0000end"
