package jr.brian.thorsm.ui.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.apps.AppEntry
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.OutcomeBanner
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.apps.AppBackupsCard
import jr.brian.thorsm.ui.apps.AppBackupsIntent
import jr.brian.thorsm.ui.apps.AppBackupsPane
import jr.brian.thorsm.ui.apps.AppBackupsUiState
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.FocusCard
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.onboarding.TourSpot
import jr.brian.thorsm.ui.onboarding.tourTarget
import jr.brian.thorsm.ui.snapshots.SnapshotsCard
import jr.brian.thorsm.ui.snapshots.SnapshotsIntent
import jr.brian.thorsm.ui.snapshots.SnapshotsPane
import jr.brian.thorsm.ui.snapshots.SnapshotsUiState
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.sync.SyncConflictHost
import jr.brian.thorsm.ui.tools.sync.SyncGroupEditorPane
import jr.brian.thorsm.ui.tools.sync.SyncGroupsCard
import jr.brian.thorsm.ui.tools.sync.SyncIntent
import jr.brian.thorsm.ui.tools.sync.SyncUiState
import jr.brian.thorsm.ui.tools.sync.rememberSyncNotifications
import jr.brian.thorsm.ui.tools.sync.showNotificationsOff
import jr.brian.thorsm.ui.top.SectionPane
import java.io.File
import kotlinx.coroutines.launch

/** Report, Apps, Emulators, Snapshots and App backups tools for the active (or last run) version. */
@Composable
fun ToolsScreen(
    state: ToolsUiState,
    control: ControlUiState,
    onIntent: (ToolsIntent) -> Unit,
    onControl: (ControlIntent) -> Unit,
    reportFile: (String) -> File?,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    snapshots: SnapshotsUiState = SnapshotsUiState(),
    onSnapshotsIntent: (SnapshotsIntent) -> Unit = {},
    appBackups: AppBackupsUiState = AppBackupsUiState(),
    onAppBackupsIntent: (AppBackupsIntent) -> Unit = {},
    sync: SyncUiState = SyncUiState(),
    onSyncIntent: (SyncIntent) -> Unit = {},
) {
    val context = LocalContext.current
    val syncNotifications = rememberSyncNotifications(onSyncIntent)
    val report = state.report
    val apps = state.local.apps
    val emulators = state.local.emulators
    val gamesPicker = state.gamesPicker
    // The report viewer and the pickers replace this pane, taking the focused button with them. Focus goes back to
    // the button that opened them, so the gamepad never ends up with nothing focused.
    val reportButton = remember { FocusRequester() }
    val appsButton = remember { FocusRequester() }
    val emulatorsButton = remember { FocusRequester() }
    val snapshotsButton = remember { FocusRequester() }
    val appBackupsButton = remember { FocusRequester() }
    val syncButton = remember { FocusRequester() }
    var returnFocus by remember { mutableStateOf<FocusRequester?>(null) }
    when {
        state.local.showReport && report != null -> {
            returnFocus = reportButton
            ReportViewer(
                report = report,
                shareError = state.local.shareError,
                onShare = {
                    val shared = reportFile(report.folder)?.let { shareReport(context, it) } ?: false
                    if (!shared) onIntent(ToolsIntent.ShareFailed(report.folder))
                },
                onClose = { onIntent(ToolsIntent.CloseReport) },
                onLeaveLeft = onLeaveLeft,
                modifier = modifier,
            )
        }
        // Over Choose emulators when opened from there; its emulator gets focus back when it closes.
        gamesPicker != null -> GamesPickerPane(gamesPicker, onIntent, onLeaveLeft, modifier)
        snapshots.open -> {
            returnFocus = snapshotsButton
            SnapshotsPane(snapshots, state.snapshot.profile.name, onSnapshotsIntent, onLeaveLeft, modifier)
        }
        appBackups.open -> {
            returnFocus = appBackupsButton
            AppBackupsPane(appBackups, state.snapshot.profile.name, onAppBackupsIntent, onLeaveLeft, modifier)
        }
        sync.group(sync.conflict) != null -> {
            // The Linked games card puts focus back itself (SyncUiState.focus): on the row, not always Link a game.
            SyncConflictHost(
                requireNotNull(sync.group(sync.conflict)), sync.busy, sync.picking, syncNotifications.onIntent, onLeaveLeft, modifier,
                shrinkPick = sync.shrinkPick,
            )
        }
        sync.editor != null -> {
            SyncGroupEditorPane(sync.editor, sync.apps, syncNotifications.onIntent, onLeaveLeft, modifier)
        }
        apps != null -> {
            returnFocus = appsButton
            AppsPickerPane(apps, onIntent, onLeaveLeft, modifier)
        }
        emulators != null -> {
            returnFocus = emulatorsButton
            EmulatorsPickerPane(emulators, onIntent, onLeaveLeft, modifier, games = state.gamesOverview)
        }
        else -> {
            ToolsHome(
                state, control, onIntent, onControl, onLeaveLeft,
                ToolsButtons(reportButton, appsButton, emulatorsButton, snapshotsButton, appBackupsButton, syncButton), modifier, snapshots,
                onSnapshotsIntent, appBackups, onAppBackupsIntent, sync, syncNotifications.onIntent,
                notificationsOff = showNotificationsOff(sync, syncNotifications.allowed),
                onOpenNotificationSettings = syncNotifications.onOpenSettings,
            )
            returnFocus?.let { target ->
                LaunchedEffect(target) {
                    target.requestFocusOrLog(TAG) { "the Tools button that opened the closed pane" }
                    returnFocus = null
                }
            }
        }
    }
    CommandDialogs(control, onControl)
}

@Composable
private fun ToolsHome(
    state: ToolsUiState,
    control: ControlUiState,
    onIntent: (ToolsIntent) -> Unit,
    onControl: (ControlIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    buttons: ToolsButtons,
    modifier: Modifier = Modifier,
    snapshots: SnapshotsUiState = SnapshotsUiState(),
    onSnapshotsIntent: (SnapshotsIntent) -> Unit = {},
    appBackups: AppBackupsUiState = AppBackupsUiState(),
    onAppBackupsIntent: (AppBackupsIntent) -> Unit = {},
    sync: SyncUiState = SyncUiState(),
    onSyncIntent: (SyncIntent) -> Unit = {},
    notificationsOff: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
) {
    val colors = ThorSmTheme.colors
    val folder = state.folder
    val busy = state.snapshot.busy != null
    val capabilities = state.snapshot.profile.capabilities
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SectionHeader(
            stringResource(R.string.tools_title),
            Modifier.tourTarget(TourSpot.TOOLS, scrollTo = true),
            subtitle = folder?.let { stringResource(R.string.tools_subtitle, it) } ?: stringResource(R.string.tools_no_version),
        )
        control.snapshot.lastOutcome?.let { OutcomeBanner(it, control.appNames, onDismiss = { onControl(ControlIntent.DismissOutcome) }) }
        state.local.message?.let { message ->
            ControlsCard {
                Text(message.resolve(), style = ThorSmTheme.type.body, color = colors.danger)
                ThorButton(stringResource(R.string.action_dismiss), { onIntent(ToolsIntent.DismissMessage) })
            }
        }
        if (capabilities.watchedApps) {
            WatchedAppsCard(
                state.watched, enabled = folder != null && !busy, onOpen = { onIntent(ToolsIntent.OpenApps) }, openButton = buttons.apps,
                modifier = Modifier.tourTarget(TourSpot.TOOLS),
            )
        }
        if (capabilities.watchedEmulators) {
            WatchedEmulatorsCard(
                emulators = state.watchedEmulators,
                scriptName = state.snapshot.profile.name,
                saved = state.local.emulatorsSaved,
                enabled = folder != null && !busy,
                onOpen = { onIntent(ToolsIntent.OpenEmulators) },
                openButton = buttons.emulators,
                games = state.gamesOverview,
                onGamesIntent = onIntent,
                modifier = Modifier.tourTarget(TourSpot.TOOLS),
            )
        }
        if (sync.available && capabilities.syncGroups) {
            SyncGroupsCard(
                sync, state.snapshot.profile.name, state.snapshot.profile.config?.file.orEmpty(), enabled = folder != null && !busy,
                onIntent = onSyncIntent, linkButton = buttons.sync, modifier = Modifier.tourTarget(TourSpot.TOOLS),
                notificationsOff = notificationsOff, onOpenNotificationSettings = onOpenNotificationSettings,
            )
            LaunchedEffect(folder) { onSyncIntent(SyncIntent.Refresh) }
        }
        if (snapshots.available) {
            SnapshotsCard(
                snapshots, state.snapshot.profile.name, enabled = folder != null && !busy,
                onOpen = { onSnapshotsIntent(SnapshotsIntent.Open) }, openButton = buttons.snapshots,
                modifier = Modifier.tourTarget(TourSpot.TOOLS),
            )
        }
        if (appBackups.available) {
            AppBackupsCard(
                appBackups, state.snapshot.profile.name, enabled = folder != null && !busy,
                onOpen = { onAppBackupsIntent(AppBackupsIntent.Open) }, openButton = buttons.appBackups,
                modifier = Modifier.tourTarget(TourSpot.TOOLS),
            )
        }
        val reportFile = state.snapshot.profile.reportFile
        if (capabilities.report && reportFile != null) {
            ReportCard(
                reportFile = reportFile,
                enabled = folder != null && !busy,
                hasReport = state.report != null,
                onReport = { onIntent(ToolsIntent.RunReport) },
                onView = { onIntent(ToolsIntent.OpenReport) },
                reportButton = buttons.report,
                onSendDeviceReport = deviceReportSender(state, onIntent),
                deviceReportNote = state.local.deviceReportNote,
                modifier = Modifier.tourTarget(TourSpot.TOOLS).tourTarget(TourSpot.REPORT, scrollTo = true),
            )
        }
    }
}

/** The buttons that open a viewer or picker over Tools, which get focus back when it closes. */
private class ToolsButtons(
    val report: FocusRequester,
    val apps: FocusRequester,
    val emulators: FocusRequester,
    val snapshots: FocusRequester,
    val appBackups: FocusRequester,
    val sync: FocusRequester,
)

@Composable
fun AppsPickerPane(picker: AppsPicker, onIntent: (ToolsIntent) -> Unit, onLeaveLeft: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val motion = ThorSmTheme.motion
    val entry = rememberListEntryFocus()
    val saveButton = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    BackHandler { onIntent(ToolsIntent.CloseApps) }
    // Focus starts on Close (Save waits for the list), then moves to the first app once the list is in.
    ListEntryFocusEffect(entry, hasRows = !picker.loading && picker.installed.isNotEmpty(), logTag = TAG)
    // Start: back up to Save from anywhere in a long list.
    val startToSave = Modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.ButtonStart || picker.loading) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) {
            scope.launch {
                scroll.animateScrollTo(0, motion.standard())
                saveButton.requestFocusOrLog(TAG) { "the apps picker's Save button" }
            }
        }
        true
    }
    SectionPane(
        onLeaveLeft,
        sectionHints(GamepadHint(stringResource(R.string.glyph_start), stringResource(R.string.hint_to_save))),
        modifier.then(startToSave),
        scroll = scroll,
    ) {
        SectionHeader(stringResource(R.string.apps_title), subtitle = stringResource(R.string.apps_subtitle, picker.folder))
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            ThorButton(
                stringResource(R.string.apps_save), { onIntent(ToolsIntent.SaveApps) }, Modifier.testTag(ToolsTags.APPS_SAVE),
                kind = ButtonKind.Primary, enabled = !picker.loading, focusRequester = saveButton,
            )
            ThorButton(
                stringResource(R.string.action_close), { onIntent(ToolsIntent.CloseApps) },
                entry.waitingModifier.testTag(ToolsTags.APPS_CLOSE), focusRequester = entry.waiting,
            )
        }
        if (picker.saved) {
            ControlsCard {
                Text(stringResource(R.string.apps_saved), style = ThorSmTheme.type.body, color = colors.success)
                ThorButton(stringResource(R.string.apps_restart), { onIntent(ToolsIntent.Restart) }, kind = ButtonKind.Ram)
            }
        }
        if (picker.notInstalled.isNotEmpty()) {
            InfoCard {
                Text(
                    pluralStringResource(R.plurals.apps_not_installed, picker.notInstalled.size, picker.notInstalled.joinToString()),
                    style = ThorSmTheme.type.body,
                    color = colors.warning,
                )
            }
        }
        if (picker.loading) {
            Text(stringResource(R.string.apps_loading), style = ThorSmTheme.type.body, color = colors.textSecondary)
        } else if (picker.error != null) {
            // Try again leaves the screen as the list loads again: focus goes back to Close first, so it isn't lost.
            AppsListError(picker.error, onTryAgain = {
                entry.waiting.requestFocusOrLog(TAG) { "the apps picker's Close button" }
                onIntent(ToolsIntent.RetryApps)
            })
        } else if (picker.installed.isEmpty()) {
            Text(stringResource(R.string.apps_empty), style = ThorSmTheme.type.body, color = colors.textSecondary)
        }
        picker.installed.forEachIndexed { index, app ->
            AppRow(
                app = app,
                checked = app.packageName in picker.selected,
                onToggle = { onIntent(ToolsIntent.ToggleApp(app.packageName)) },
                modifier = Modifier
                    .testTag(ToolsTags.app(app.packageName))
                    .then(if (index == 0) Modifier.focusRequester(entry.firstRow) else Modifier),
            )
        }
    }
}

/** Why the apps list couldn't be made, with Try again to run it again. */
@Composable
fun AppsListError(error: UiText, onTryAgain: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        Text(
            error.resolve(),
            style = ThorSmTheme.type.body,
            color = ThorSmTheme.colors.danger,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        ThorButton(stringResource(R.string.action_try_again), onTryAgain, Modifier.testTag(ToolsTags.APPS_TRY_AGAIN))
    }
}

/**
 * Opens the picker for the apps the script watches, with the first few watched apps' icons beside the button. Shown in
 * Active and in Tools.
 */
@Composable
fun WatchedAppsCard(
    watched: List<AppEntry>,
    enabled: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    openButton: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.tools_apps_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.tools_apps_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            ThorButton(
                stringResource(R.string.tools_apps_open), onOpen, Modifier.testTag(ToolsTags.OPEN_APPS),
                kind = ButtonKind.Primary, enabled = enabled, focusRequester = openButton,
            )
            WatchedIcons(watched)
        }
    }
}

/** Up to [WATCHED_PREVIEW] icons, then "+N" for the rest. Read out as the apps' names. */
@Composable
fun WatchedIcons(watched: List<AppEntry>, modifier: Modifier = Modifier) {
    if (watched.isEmpty()) return
    val names = watched.joinToString { it.label }
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = names },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
    ) {
        watched.take(WATCHED_PREVIEW).forEach { AppIcon(it.packageName) }
        val more = watched.size - WATCHED_PREVIEW
        if (more > 0) {
            Text(stringResource(R.string.apps_more, more), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
        }
    }
}

private const val WATCHED_PREVIEW = 8

private const val TAG = "ToolsScreen"

@Composable
fun AppRow(app: AppEntry, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    FocusCard(onToggle, modifier.fillMaxWidth(), highlighted = checked) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Icon(
                imageVector = if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                contentDescription = stringResource(if (checked) R.string.apps_watched else R.string.apps_not_watched),
                tint = if (checked) colors.ram else colors.textSecondary,
            )
            AppIcon(app.packageName)
            Column(Modifier.weight(1f)) {
                Text(app.label, style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
                if (app.label != app.packageName) {
                    Text(app.packageName, style = ThorSmTheme.type.caption, color = colors.textTertiary)
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun ToolsScreenOutcomePreview() {
    PreviewSurface {
        val outcome = CommandOutcome.Done("8.3-16gb", AynRamScriptCommands.START_PLUS, PreviewData.watchingStatus)
        val snapshot = PreviewData.snapshot.copy(lastOutcome = outcome)
        ToolsScreen(
            state = ToolsUiState(snapshot),
            control = ControlUiState(snapshot, appNames = PreviewData.appNames),
            onIntent = {},
            onControl = {},
            reportFile = { null },
            onLeaveLeft = {},
        )
    }
}

@ThemePreviews
@Composable
private fun WatchedAppsCardPreview() {
    PreviewSurface {
        WatchedAppsCard(
            watched = listOf(AppEntry("com.droiddeck.launcher", "DroidDeck"), AppEntry("com.android.settings", "Settings")),
            enabled = true,
            onOpen = {},
        )
    }
}

@ThemePreviews
@Composable
private fun AppRowPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            AppRow(AppEntry("com.droiddeck.launcher", "DroidDeck"), checked = true, onToggle = {})
            AppRow(AppEntry("org.ppsspp.ppsspp", "org.ppsspp.ppsspp"), checked = false, onToggle = {})
        }
    }
}

@ThemePreviews
@Composable
private fun AppsPickerErrorPreview() {
    PreviewSurface {
        AppsPickerPane(
            AppsPicker("8.3-16gb", loading = false, error = UiText.Res(R.string.apps_list_canceled)),
            onIntent = {},
            onLeaveLeft = {},
        )
    }
}
