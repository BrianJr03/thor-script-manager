package jr.brian.thorsm.ui.versions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.data.InstallProgress
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.domain.InstalledVersion
import jr.brian.thorsm.domain.StartModes
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.OutcomeBanner
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.commandDialogAction
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.FocusCard
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.ReleaseNotesBody
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.gamepadActions
import jr.brian.thorsm.ui.formatDate
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.SectionPane
import jr.brian.thorsm.ui.withAppNames
import java.time.Instant

/**
 * One script's page in Browse: its installed version folders and the GitHub releases to install from. [pageActions]
 * sit under the header (Browse's way back and Make active).
 */
@Composable
fun VersionsScreen(
    state: VersionsUiState,
    control: ControlUiState,
    onIntent: (VersionsIntent) -> Unit,
    onControl: (ControlIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    pageActions: @Composable ColumnScope.() -> Unit = {},
) {
    var actionsFor by remember { mutableStateOf<String?>(null) }
    val hints = sectionHints(GamepadHint(stringResource(R.string.glyph_x), stringResource(R.string.hint_delete)))
    val profile = state.snapshot.profile
    // Releases' Refresh sits at the right end of its title row, so the D-pad would pass it by between the full-width
    // cards above and below: the last installed version and the first release point at it.
    val refresh = remember { FocusRequester() }
    val toRefresh = refresh.takeUnless { state.releases.loading }
    SectionPane(onLeaveLeft, hints, modifier) {
        SectionHeader(profile.name, subtitle = stringResource(R.string.versions_subtitle, profile.installDir))
        pageActions()
        state.local.message?.let { MessageCard(it.resolve()) { onIntent(VersionsIntent.DismissMessage) } }
        control.snapshot.lastOutcome?.let { OutcomeBanner(it, control.appNames, onDismiss = { onControl(ControlIntent.DismissOutcome) }) }
        InstalledList(
            snapshot = state.snapshot,
            isLocked = state::isLocked,
            appNames = control.appNames,
            onActions = { actionsFor = it },
            onDelete = { onIntent(VersionsIntent.RequestDelete(it)) },
            downTo = toRefresh,
        )
        ReleasesList(state, onIntent, refresh, upTo = toRefresh)
    }
    val start = StartModes.start(state.snapshot.profile, control.startMode)
    val folder = actionsFor
    if (folder != null && start != null) {
        VersionActionsDialog(
            folder = folder,
            replaces = state.snapshot.startReplaces(folder),
            start = start,
            onStart = { command -> actionsFor = null; onControl(ControlIntent.Run(folder, command)) },
            onDelete = { actionsFor = null; onIntent(VersionsIntent.RequestDelete(folder)) },
            onDismiss = { actionsFor = null },
        )
    }
    VersionsDialogs(state, onIntent)
    StartNewVersionPrompt(state, onIntent, onControl)
    CleanupPrompt(state, control, onIntent)
    CommandDialogs(control, onControl)
}

@Composable
private fun MessageCard(text: String, onDismiss: () -> Unit) {
    ControlsCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            ThorButton(stringResource(R.string.action_dismiss), onDismiss, Modifier.testTag(VersionsTags.DISMISS_MESSAGE))
        }
    }
}

@Composable
private fun InstalledList(
    snapshot: ScriptSnapshot,
    isLocked: (String) -> Boolean,
    appNames: Map<String, String>,
    onActions: (String) -> Unit,
    onDelete: (String) -> Unit,
    downTo: FocusRequester?,
) {
    Text(stringResource(R.string.versions_installed_title), style = ThorSmTheme.type.title, color = ThorSmTheme.colors.textPrimary)
    if (snapshot.versions.isEmpty()) {
        Text(stringResource(R.string.versions_installed_empty), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
    }
    snapshot.versions.forEachIndexed { index, version ->
        val last = index == snapshot.versions.lastIndex
        InstalledVersionCard(
            version = version,
            isActive = version.folderName == snapshot.active.activeFolder,
            isLastRan = version.folderName == snapshot.active.lastRanFolder,
            running = snapshot.active.running == true && version.folderName == snapshot.active.activeFolder,
            onActivate = { onActions(version.folderName) },
            modifier = Modifier
                .testTag(VersionsTags.installed(version.folderName))
                .focusProperties { if (last) downTo?.let { down = it } }
                .gamepadActions(onX = { onDelete(version.folderName) }),
            legacy = version.folderName == snapshot.profile.legacyFolder,
            locked = isLocked(version.folderName),
            appNames = appNames,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstalledVersionCard(
    version: InstalledVersion,
    isActive: Boolean,
    isLastRan: Boolean,
    running: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
    /** A manual install whose files sit in the install root (the profile's legacy folder). */
    legacy: Boolean = false,
    /** The script has locked this version's folder, so other apps can't change its files. */
    locked: Boolean = false,
    /** App names to show in place of the packages its status line names. */
    appNames: Map<String, String> = emptyMap(),
) {
    val colors = ThorSmTheme.colors
    FocusCard(onActivate, modifier.fillMaxWidth(), highlighted = isActive) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            val name = if (legacy) {
                stringResource(R.string.versions_legacy_name, version.tag)
            } else {
                version.releaseName
            }
            Text(name, style = ThorSmTheme.type.title, color = colors.textPrimary, modifier = Modifier.weight(1f))
            FlowRow(Modifier.pillInRow(), horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
                if (running) StatusPill(stringResource(R.string.state_running), colors.ram)
                if (isActive) StatusPill(stringResource(R.string.pill_active), colors.accent)
                if (locked) LockedPill()
                if (isLastRan) StatusPill(stringResource(R.string.pill_last_ran), colors.textSecondary)
                if (version.hasConf) StatusPill(stringResource(R.string.pill_conf), colors.cache)
            }
        }
        val status = version.status
        Text(
            text = if (status?.time != null) {
                stringResource(R.string.versions_status_line, formatDateTime(status.time), withAppNames(status.state, appNames))
            } else {
                stringResource(R.string.versions_never_run)
            },
            style = ThorSmTheme.type.body,
            color = colors.textSecondary,
        )
        version.updatedFrom?.let { from ->
            Text(stringResource(R.string.versions_self_updated, from), style = ThorSmTheme.type.body, color = colors.textSecondary)
        }
        Text(version.shellPath, style = ThorSmTheme.type.mono, color = colors.textTertiary)
    }
}

/** Read-only: no click or focus of its own, so the D-pad passes over it with the card. */
@Composable
private fun LockedPill() {
    val description = stringResource(R.string.pill_locked_description)
    StatusPill(
        stringResource(R.string.pill_locked),
        ThorSmTheme.colors.textSecondary,
        Modifier.clearAndSetSemantics { contentDescription = description },
    )
}

@Composable
private fun ReleasesList(state: VersionsUiState, onIntent: (VersionsIntent) -> Unit, refresh: FocusRequester, upTo: FocusRequester?) {
    val releases = state.releases
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.versions_releases_title), style = ThorSmTheme.type.title, color = ThorSmTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        ThorButton(
            stringResource(R.string.action_refresh),
            { onIntent(VersionsIntent.LoadReleases(force = true)) },
            Modifier.testTag(VersionsTags.REFRESH),
            enabled = !releases.loading,
            focusRequester = refresh,
        )
    }
    when {
        releases.loading -> Text(stringResource(R.string.versions_releases_loading), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
        releases.error != null -> Text(stringResource(R.string.versions_releases_error, releases.error), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.danger)
    }
    val installed = state.snapshot.versions.map { it.releaseName }.toSet()
    releases.releases.forEachIndexed { index, release ->
        ReleaseCard(
            release = release,
            latest = index == 0,
            installedPackages = release.assets.keys.filter { InstalledVersion.folderName(release.tag, it) in installed }.map { stringResource(it.labelRes) },
            onActivate = { onIntent(VersionsIntent.OpenInstall(release)) },
            modifier = Modifier
                .testTag(VersionsTags.release(release.tag))
                .focusProperties { if (index == 0) upTo?.let { up = it } },
        )
    }
}

@Composable
fun ReleaseCard(
    release: Release,
    latest: Boolean,
    installedPackages: List<String>,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    FocusCard(onActivate, modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            Text(release.tag, style = ThorSmTheme.type.title, color = colors.textPrimary)
            release.publishedAt?.let { Text(formatDate(it), style = ThorSmTheme.type.body, color = colors.textSecondary, modifier = Modifier.weight(1f)) }
            if (latest) StatusPill(stringResource(R.string.pill_latest), colors.ram, Modifier.pillInRow())
            if (release.prerelease) StatusPill(stringResource(R.string.pill_prerelease), colors.warning, Modifier.pillInRow())
        }
        if (installedPackages.isNotEmpty()) {
            Text(stringResource(R.string.versions_installed_packages, installedPackages.joinToString()), style = ThorSmTheme.type.label, color = colors.ram)
        }
        val notes = remember(release.notes) { ReleaseNotesText.readable(release.notes) }
        if (notes.isNotEmpty()) {
            Text(notes, style = ThorSmTheme.type.body, color = colors.textSecondary, maxLines = NOTES_PREVIEW_LINES, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun VersionActionsDialog(
    folder: String,
    replaces: Boolean,
    start: ScriptCommandSpec,
    onStart: (ScriptCommandSpec) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    ThorDialog(
        title = folder,
        confirm = commandDialogAction(start, onStart),
        dismiss = DialogAction(stringResource(R.string.action_delete), onDelete, ButtonKind.Danger),
        onDismiss = onDismiss,
    ) {
        DialogText(stringResource(if (replaces) R.string.versions_actions_replaces else R.string.versions_actions_body))
    }
}

@Composable
private fun VersionsDialogs(state: VersionsUiState, onIntent: (VersionsIntent) -> Unit) {
    state.local.install?.let { InstallDialogView(it, state.releases.install, onIntent) }
    state.local.copyConf?.let { offer ->
        ThorDialog(
            title = stringResource(R.string.copy_conf_title),
            confirm = DialogAction(stringResource(R.string.copy_conf_confirm), { onIntent(VersionsIntent.AcceptCopyConf) }, ButtonKind.Primary),
            dismiss = DialogAction(stringResource(R.string.copy_conf_decline), { onIntent(VersionsIntent.DeclineCopyConf) }),
            onDismiss = { onIntent(VersionsIntent.DeclineCopyConf) },
        ) {
            DialogText(stringResource(R.string.copy_conf_body, offer.from, offer.configFile, offer.to))
        }
    }
    state.local.deleteFolder?.let { folder ->
        ThorDialog(
            title = stringResource(R.string.delete_title, folder),
            confirm = DialogAction(stringResource(R.string.action_delete), { onIntent(VersionsIntent.ConfirmDelete) }, ButtonKind.Danger),
            dismiss = DialogAction(stringResource(R.string.action_cancel), { onIntent(VersionsIntent.CancelDelete) }),
            onDismiss = { onIntent(VersionsIntent.CancelDelete) },
        ) {
            DialogText(stringResource(R.string.delete_body))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstallDialogView(dialog: InstallDialog, progress: InstallProgress?, onIntent: (VersionsIntent) -> Unit) {
    val installing = progress != null
    ThorDialog(
        title = stringResource(R.string.install_title, dialog.release.tag),
        confirm = DialogAction(
            installLabel(dialog, installing),
            { if (!installing) onIntent(VersionsIntent.ConfirmInstall) },
            ButtonKind.Primary,
        ),
        dismiss = DialogAction(stringResource(R.string.action_cancel), { if (!installing) onIntent(VersionsIntent.CancelInstall) }),
        onDismiss = { if (!installing) onIntent(VersionsIntent.CancelInstall) },
        // Wide for the notes, which scroll on their own in the space left, so the package choice and buttons stay put.
        scrollBody = false,
        wide = true,
    ) {
        if (dialog.choosePackage) PackageChoice(dialog, onIntent)
        Text(
            stringResource(R.string.install_target, dialog.rootName, InstalledVersion.folderName(dialog.release.tag, dialog.selected)),
            style = ThorSmTheme.type.mono,
            color = ThorSmTheme.colors.textTertiary,
        )
        val notes = remember(dialog.release.notes) { ReleaseNotesText.readable(dialog.release.notes) }
        if (notes.isNotEmpty()) ReleaseNotesBody(notes)
        progress?.let { InstallProgressBar(it) }
    }
}

/** "Install 16 GB", or just "Install" when the profile has a single package. */
@Composable
private fun installLabel(dialog: InstallDialog, installing: Boolean): String = when {
    !dialog.choosePackage -> stringResource(if (installing) R.string.install_working_single else R.string.install_confirm_single)
    else -> stringResource(if (installing) R.string.install_working else R.string.install_confirm, stringResource(dialog.selected.labelRes))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackageChoice(dialog: InstallDialog, onIntent: (VersionsIntent) -> Unit) {
    DialogText(stringResource(R.string.install_ram_hint, stringResource(dialog.recommended.labelRes)))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        dialog.packages.forEach { pkg ->
            ChoiceChip(stringResource(pkg.labelRes), selected = pkg == dialog.selected, onClick = { onIntent(VersionsIntent.SelectPackage(pkg)) })
        }
    }
}

@Composable
private fun InstallProgressBar(progress: InstallProgress) {
    val colors = ThorSmTheme.colors
    if (progress.total > 0) {
        LinearProgressIndicator(
            progress = { progress.bytes.toFloat() / progress.total },
            modifier = Modifier.fillMaxWidth(),
            color = colors.ram,
            trackColor = colors.surfaceHigh,
        )
    } else {
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.ram, trackColor = colors.surfaceHigh)
    }
}

private const val NOTES_PREVIEW_LINES = 4

@ThemePreviews
@Composable
private fun InstalledVersionCardPreview() {
    PreviewSurface {
        InstalledVersionCard(PreviewData.versions[1], isActive = true, isLastRan = true, running = true, onActivate = {})
    }
}

@ThemePreviews
@Composable
private fun InstalledVersionCardLockedPreview() {
    PreviewSurface {
        InstalledVersionCard(PreviewData.versions[1], isActive = true, isLastRan = true, running = true, onActivate = {}, locked = true)
    }
}

@ThemePreviews
@Composable
private fun InstalledVersionCardSelfUpdatedPreview() {
    PreviewSurface {
        InstalledVersionCard(PreviewData.selfUpdatedVersion, isActive = true, isLastRan = true, running = true, onActivate = {})
    }
}

@ThemePreviews
@Composable
private fun InstalledVersionCardAppNamesPreview() {
    PreviewSurface {
        InstalledVersionCard(
            PreviewData.versions[1].copy(status = PreviewData.watchingStatus),
            isActive = true,
            isLastRan = true,
            running = true,
            onActivate = {},
            appNames = PreviewData.appNames,
        )
    }
}

@ThemePreviews
@Composable
private fun ReleaseCardLongNotesPreview() {
    PreviewSurface {
        ReleaseCard(PREVIEW_RELEASE, latest = true, installedPackages = emptyList(), onActivate = {})
    }
}

private val PREVIEW_RELEASE = Release(
    tag = "8.7",
    name = "8.7",
    publishedAt = Instant.parse("2026-12-08T10:00:00Z"),
    notes = List(4) {
        "After a game, more RAM now goes back to power saving. The GPU keeps some freed memory for itself, and on one " +
            "Thor Max this held back most of the RAM."
    }.joinToString("\n\n") + "\n\n<p align=\"center\"><a href=\"https://example.com\"><img alt=\"Badge\" src=\"x\"/></a></p>",
    prerelease = false,
    assets = emptyMap(),
)

@ThemePreviews
@Composable
private fun VersionsScreenPreview() {
    PreviewSurface {
        VersionsScreen(VersionsUiState(snapshot = PreviewData.snapshot), ControlUiState(PreviewData.snapshot), {}, {}, {})
    }
}
