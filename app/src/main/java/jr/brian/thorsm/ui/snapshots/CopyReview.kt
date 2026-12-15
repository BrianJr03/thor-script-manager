package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.snapshots.CopyFile
import jr.brian.thorsm.data.snapshots.CopyFileAction
import jr.brian.thorsm.data.snapshots.CopyPlan
import jr.brian.thorsm.data.snapshots.CopyRefusal
import jr.brian.thorsm.data.snapshots.CopyWarning
import jr.brian.thorsm.data.snapshots.KeptFile
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotGames
import jr.brian.thorsm.data.snapshots.SnapshotReason
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.formatDate
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.ListEntryFocus
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.formatBytes
import java.time.Instant

/**
 * The review step: while the plan is made, a note; when it couldn't be or SaveScript refuses, one red note in place of
 * the files; else the warnings (Steam Cloud, a profile to pick), one focusable row per file, and the sum-up.
 */
internal fun LazyListScope.reviewItems(
    state: SnapshotsUiState,
    flow: CopyFlow,
    entry: ListEntryFocus,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
) {
    when (val plan = flow.plan) {
        null, CopyPlanState.Loading -> item(key = NOTE) { CopyNote(stringResource(R.string.copy_save_planning), ThorSmTheme.colors.accent) }
        is CopyPlanState.Failed -> item(key = NOTE) { CopyNote(plan.reason.resolve(), ThorSmTheme.colors.danger) }
        is CopyPlanState.Ready -> {
            val refusal = plan.plan.refusal
            if (refusal != null) {
                item(key = NOTE) { CopyNote(refusalText(refusal), ThorSmTheme.colors.danger) }
                return
            }
            item(key = NOTE) { CopyWarnings(plan.plan, flow.profile, emulatorTitle(state, flow.app.orEmpty()), onIntent) }
            itemsIndexed(plan.plan.files, key = { _, file -> file.path }) { index, file ->
                CopyFileRow(file, onLeaveLeft, Modifier.testTag(SnapshotsTags.copyFile(file.path)).firstRow(index, entry))
            }
            item(key = SUMMARY) { CopySummary(plan.plan) }
        }
    }
}

/** Why SaveScript won't copy, in the user's words where ThorSM knows the reason, else in SaveScript's. */
@Composable
private fun refusalText(refusal: CopyRefusal): String = when (refusal.code) {
    CopyRefusal.NO_CONTAINER -> stringResource(R.string.copy_save_refuse_missing)
    CopyRefusal.STEAM_USERDATA -> stringResource(R.string.copy_save_refuse_userdata)
    else -> stringResource(R.string.copy_save_refuse_other, refusal.message)
}

/**
 * The gold warnings over the files: Steam Cloud, the target app ([appName]) running, and a profile that differs with a
 * chooser for the target's.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CopyWarnings(plan: CopyPlan, profile: String?, appName: String, onIntent: (SnapshotsIntent) -> Unit) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    if (plan.warnings.isEmpty()) return
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        plan.warnings.forEach { warning ->
            when (warning) {
                CopyWarning.SteamCloud -> Text(stringResource(R.string.copy_save_warn_cloud), style = ThorSmTheme.type.body, color = colors.warning)
                is CopyWarning.AppRunning -> Text(runningNote(appName, warning.names).resolve(), style = ThorSmTheme.type.body, color = colors.warning)
                is CopyWarning.ProfileMismatch -> {
                    val target = profile ?: warning.targets.firstOrNull().orEmpty()
                    Text(stringResource(R.string.copy_save_warn_profile, warning.source, target), style = ThorSmTheme.type.body, color = colors.warning)
                    if (warning.targets.size > 1) {
                        Text(stringResource(R.string.copy_save_change_profile), style = ThorSmTheme.type.label, color = colors.textSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            warning.targets.forEach { name ->
                                ChoiceChip(name, name == profile, { onIntent(SnapshotsIntent.CopyPickProfile(name)) }, Modifier.testTag(SnapshotsTags.copyProfile(name)))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One file the copy writes: its path, New / Overwrite / Target newer, its size and date. Focusable, so it can be read. */
@Composable
fun CopyFileRow(file: CopyFile, onLeaveLeft: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    // Same bytes in the target: never "Target newer", whatever the times say.
    val targetNewer = file.targetNewer && file.action == CopyFileAction.OVERWRITE
    BrowserRow(onActivate = {}, onFocused = {}, onLeaveLeft = onLeaveLeft, tall = targetNewer, modifier = modifier) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xxs)) {
            Text(file.path, style = ThorSmTheme.type.subtitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (targetNewer) Text(targetNewerNote(file), style = ThorSmTheme.type.caption, color = colors.danger)
        }
        when {
            file.action == CopyFileAction.SAME -> StatusPill(stringResource(R.string.copy_save_same), colors.textSecondary, Modifier.pillInRow())
            file.action == CopyFileAction.NEW -> StatusPill(stringResource(R.string.copy_save_new), colors.success, Modifier.pillInRow())
            targetNewer -> StatusPill(stringResource(R.string.copy_save_target_newer), colors.danger, Modifier.pillInRow())
            else -> StatusPill(stringResource(R.string.copy_save_overwrite), colors.warning, Modifier.pillInRow())
        }
        Text(formatBytes(file.bytes), style = ThorSmTheme.type.label, color = colors.textSecondary)
        if (file.mtime > 0) Text(formatDate(Instant.ofEpochSecond(file.mtime)), style = ThorSmTheme.type.label, color = colors.textSecondary)
    }
}

/** "The target's copy is newer: Dec 10, 2026", the date left out when SaveScript didn't give one. */
@Composable
private fun targetNewerNote(file: CopyFile): String {
    val date = file.targetMtime?.takeIf { it > 0 }?.let { formatDate(Instant.ofEpochSecond(it)) }
        ?: return stringResource(R.string.copy_save_target_newer_note)
    return stringResource(R.string.copy_save_target_newer_date, date)
}

/** "6 files · 1.5 MB · 4 already the same", with what the copy leaves alone in the target after it. */
@Composable
private fun CopySummary(plan: CopyPlan) {
    val count = plan.files.size
    val same = plan.files.count { it.action == CopyFileAction.SAME }
    val total = pluralStringResource(R.plurals.copy_save_summary, count, count, formatBytes(plan.bytes))
    val files = if (same == 0) total else pluralStringResource(R.plurals.copy_save_summary_same, same, total, same)
    val kept = plan.kept.map { it.path.substringAfterLast('/') }.distinct()
    val text = if (kept.isEmpty()) files else stringResource(R.string.copy_save_keeps, files, kept.joinToString())
    Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
}

/**
 * Asks before the copy runs: that the target app is closed first, that its saves are kept in a safety snapshot first,
 * and that nothing in the target is deleted. Focus starts on Cancel, and B cancels, so a stray A doesn't copy.
 */
@Composable
fun CopySaveDialog(state: SnapshotsUiState, flow: CopyFlow, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val app = emulatorTitle(state, flow.app.orEmpty())
    ThorDialog(
        title = stringResource(R.string.copy_save_confirm_title, flow.chosenGame?.name.orEmpty(), app),
        confirm = DialogAction(stringResource(R.string.copy_save_start), onConfirm, ButtonKind.Danger),
        dismiss = DialogAction(stringResource(R.string.action_cancel), onCancel),
        onDismiss = onCancel,
        focusDismiss = true,
        modifier = modifier,
    ) {
        CopySaveDialogBody(app)
    }
}

@Composable
private fun CopySaveDialogBody(app: String) {
    DialogText(stringResource(R.string.copy_save_confirm_closes, app))
    DialogText(stringResource(R.string.copy_save_confirm_safety))
    DialogText(stringResource(R.string.copy_save_confirm_merge))
}

/** The running copy, or how the last one went, under the snapshots' header. */
@Composable
fun CopyResultNote(copying: Boolean, result: CopyResult?, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val announced = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        copying -> Text(stringResource(R.string.copy_save_copying), style = ThorSmTheme.type.subtitle, color = colors.accent, modifier = announced)
        result is CopyResult.Done -> Text(
            pluralStringResource(R.plurals.copy_save_done, result.files, result.files, result.app, result.container.resolve()),
            style = ThorSmTheme.type.body,
            color = colors.success,
            modifier = announced,
        )
        result is CopyResult.Failed -> Text(
            stringResource(if (result.safetyTaken) R.string.copy_save_failed_safety else R.string.copy_save_failed, result.reason.resolve()),
            style = ThorSmTheme.type.body,
            color = colors.danger,
            modifier = announced,
        )
    }
}

private const val SUMMARY = "\u0000summary"

/** Sample Copy save to… flows for @Preview functions only: GTA IV from GameHub Lite to GameNative. */
internal object PreviewCopy {
    private const val NOW_S = 1_796_874_045L
    private const val DAY_S = 86_400L
    private const val GTA4 = "virtual_containers/local_ed496096-b57b-4b7a-bdc6-4fb9733c59a6:AppData/Roaming/Goldberg SocialClub Emu Saves/GTA IV"
    private const val ROCKSTAR = "virtual_containers/local_ed496096-b57b-4b7a-bdc6-4fb9733c59a6:AppData/Local/Rockstar Games"

    private val gamehub = WatchedEmulator("gamehub_lite", "gamehub.lite", "GameHub Lite")
    private val gamenative = WatchedEmulator("gamenative", "app.gamenative", "GameNative")
    private val snapshot = Snapshot(
        "gamehub_lite", "2026-12-10_201500", NOW_S, 7_766_808, 9, null, states = false, SnapshotReason.CLOSE,
        SnapshotGames.Chosen(listOf(GTA4, ROCKSTAR)),
    )
    private val emulator = SnapshotEmulator(gamehub, listOf(snapshot), gameNames = mapOf(GTA4 to "GTA IV", ROCKSTAR to "Rockstar Games"))

    val state = SnapshotsUiState(
        available = true, folder = "0.1.6", open = true, listed = true, emulators = listOf(emulator), selected = emulator,
        copyApps = listOf(gamehub, gamenative), selectedIsPc = true,
    )

    val flow = requireNotNull(CopyFlow.start(emulator, snapshot.id))
    val flowApp = flow.pickingGame(GTA4)
    val flowContainer = flowApp.pickingApp("gamenative").withContainers(
        "gamenative",
        CopyContainers.Ready(listOf(
            CopyContainer("xuser-CUSTOM_GAME_1926969960", UiText.Res(R.string.games_container_custom, listOf("1926969960")), hasGame = true),
            CopyContainer("xuser-STEAM_12210", UiText.Res(R.string.games_container_steam, listOf("12210")), hasGame = false),
        )),
    )
    private val reviewing = flowContainer.pickingContainer("xuser-CUSTOM_GAME_1926969960")

    val plan = CopyPlan(
        targetPath = "/data/data/app.gamenative/files/imagefs_shared/home/xuser-CUSTOM_GAME_1926969960/.wine/drive_c/users/xuser/" +
            "AppData/Roaming/Goldberg SocialClub Emu Saves/GTA IV",
        files = listOf(
            CopyFile("0F74F4C4/SGTA401", CopyFileAction.NEW, 524_288, NOW_S - 24 * DAY_S),
            CopyFile("0F74F4C4/SGTA402", CopyFileAction.OVERWRITE, 524_288, NOW_S - 24 * DAY_S),
            CopyFile(
                "0F74F4C4/SGTA403", CopyFileAction.OVERWRITE, 509_952, NOW_S - 8 * DAY_S, targetNewer = true,
                targetBytes = 509_952, targetMtime = NOW_S - DAY_S,
            ),
            CopyFile("0F74F4C4/SGTA412", CopyFileAction.SAME, 1_982_878, NOW_S - 30 * DAY_S),
        ),
        warnings = listOf(
            CopyWarning.ProfileMismatch("0F74F4C4", listOf("638303EC", "C8D2A1F0")),
            CopyWarning.SteamCloud,
            CopyWarning.AppRunning("app.gamenative, logcat, wineserver, C:/windows/system32/services.exe, start.exe, Balatro.exe"),
        ),
        kept = listOf(KeptFile("638303EC/ControlMap.dat", 11, NOW_S)),
    )
    private val request = requireNotNull(reviewing.request())
    val flowReview = reviewing.withPlan(request, CopyPlanState.Ready(plan)).copy(profile = "638303EC")
    val flowRefused = reviewing.withPlan(
        request,
        CopyPlanState.Ready(plan.copy(refusal = CopyRefusal(CopyRefusal.NO_CONTAINER, "container xuser-CUSTOM_GAME_1926969960 of gamenative is not there"))),
    )
}

@CopyPreviews
@Composable
private fun CopySaveReviewPreview() {
    PreviewSurface { CopySavePane(PreviewCopy.state, PreviewCopy.flowReview, onIntent = {}, onLeaveLeft = {}) }
}

@CopyLargeFontPreviews
@Composable
private fun CopySaveReviewLargeFontPreview() {
    PreviewSurface { CopySavePane(PreviewCopy.state, PreviewCopy.flowReview, onIntent = {}, onLeaveLeft = {}) }
}

@CopyPreviews
@Composable
private fun CopySaveRefusedPreview() {
    PreviewSurface { CopySavePane(PreviewCopy.state, PreviewCopy.flowRefused, onIntent = {}, onLeaveLeft = {}) }
}

/** The body only: a dialog draws in a window of its own, which previews leave out. */
@ThemePreviews
@Composable
private fun CopySaveDialogBodyPreview() {
    PreviewSurface { Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) { CopySaveDialogBody("GameNative") } }
}

@ThemePreviews
@Composable
private fun CopyResultNotesPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            CopyResultNote(copying = true, result = null)
            CopyResultNote(false, CopyResult.Done(3, "GameNative", UiText.Res(R.string.games_container_local_named, listOf("GTA IV"))))
            CopyResultNote(false, CopyResult.Failed(UiText.Raw("target is not writable"), safetyTaken = false))
            CopyResultNote(false, CopyResult.Failed(UiText.Raw("copy stopped halfway"), safetyTaken = true))
        }
    }
}
