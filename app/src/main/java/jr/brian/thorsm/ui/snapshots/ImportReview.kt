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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.data.snapshots.ImportGame
import jr.brian.thorsm.data.snapshots.ImportProfile
import jr.brian.thorsm.data.snapshots.ImportSource
import jr.brian.thorsm.data.snapshots.ImportTarget
import jr.brian.thorsm.data.snapshots.ImportTargetState
import jr.brian.thorsm.data.snapshots.TransferKind
import jr.brian.thorsm.data.snapshots.TransferResult
import jr.brian.thorsm.data.snapshots.TransferState
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.ListEntryFocus
import jr.brian.thorsm.ui.tools.WatchedEmulator

/**
 * The review: while the plan is made, a note; when it couldn't be or SaveScript refuses, one red note; else what the
 * file holds, the app it goes to and the Eden profile when there's a choice, its games, and that nothing changes until
 * it's restored.
 */
internal fun LazyListScope.importReviewItems(
    state: SnapshotsUiState,
    flow: ImportFlow,
    entry: ListEntryFocus,
    entryControl: ImportEntry?,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
) {
    val result = flow.result
    val blocking = flow.blockingError
    when {
        flow.plan is ImportPlanState.Failed -> item(key = NOTE) { CopyNote(flow.plan.reason.resolve(), ThorSmTheme.colors.danger) }
        result == null || flow.needsReplan -> item(key = NOTE) { CopyNote(stringResource(R.string.snapshots_import_reading), ThorSmTheme.colors.accent) }
        flow.candidates.isEmpty() -> item(key = NOTE) {
            val from = result.source?.emulator?.let { emulatorTitle(state, it) } ?: flow.file?.name.orEmpty()
            CopyNote(stringResource(R.string.snapshots_import_no_target, from), ThorSmTheme.colors.danger)
        }
        blocking != null -> item(key = NOTE) {
            CopyNote(stringResource(R.string.snapshots_transfer_refused, transferReason(blocking).resolve()), ThorSmTheme.colors.danger)
        }
        else -> {
            item(key = SUMMARY) { ImportSummary(state, result) }
            item(key = CHOICES) { ImportChoices(state, flow, entry, entryControl, onIntent) }
            itemsIndexed(result.games, key = { _, game -> game.key }) { index, game ->
                val first = index == 0 && entryControl == ImportEntry.GAME
                ImportGameRow(game, importGameName(state, flow, game), onLeaveLeft, Modifier.testTag(SnapshotsTags.importGame(game.key)).then(if (first) Modifier.focusRequester(entry.firstRow) else Modifier))
            }
            item(key = FOOTER) {
                Text(stringResource(R.string.snapshots_import_note), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
            }
        }
    }
}

/** From (app and package), when it was taken, the SaveScript that exported it, and how many games. */
@Composable
private fun ImportSummary(state: SnapshotsUiState, result: TransferResult) {
    val source = result.source
    InfoCard(Modifier.fillMaxWidth(), focusable = false) {
        source?.let {
            InfoRow(stringResource(R.string.snapshots_import_from), emulatorTitle(state, it.emulator))
            if (it.packageName.isNotEmpty()) Text(it.packageName, style = ThorSmTheme.type.mono, color = ThorSmTheme.colors.textSecondary)
            val taken = it.time.takeIf { t -> t > 0 }?.let { t -> formatDateTime(localTime(t)) } ?: stringResource(R.string.snapshots_unknown_time)
            InfoRow(stringResource(R.string.snapshots_import_taken), taken)
            it.savescriptVersion?.let { v -> InfoRow(stringResource(R.string.snapshots_import_exported_with), stringResource(R.string.snapshots_import_savescript_version, v)) }
        }
        // A pre-restore or pre-move snapshot lists no games: it holds all of the app's saves.
        val games = result.games.size
        InfoRow(
            stringResource(R.string.snapshots_detail_games),
            if (games == 0) stringResource(R.string.snapshots_import_all_saves) else pluralStringResource(R.plurals.snapshots_import_games, games, games),
        )
    }
}

/** Import into (with a choice of apps) and Into profile (with several Eden profiles), as chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportChoices(
    state: SnapshotsUiState,
    flow: ImportFlow,
    entry: ListEntryFocus,
    entryControl: ImportEntry?,
    onIntent: (SnapshotsIntent) -> Unit,
) {
    val spacing = ThorSmTheme.spacing
    val colors = ThorSmTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        if (flow.candidates.size > 1) {
            Text(stringResource(R.string.snapshots_import_into), style = ThorSmTheme.type.label, color = colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                flow.candidates.forEachIndexed { index, target ->
                    val first = index == 0 && entryControl == ImportEntry.TARGET
                    ChoiceChip(
                        emulatorTitle(state, target.emulator), target.emulator == flow.target, { onIntent(SnapshotsIntent.ImportPickTarget(target.emulator)) },
                        Modifier.testTag(SnapshotsTags.importTarget(target.emulator)).then(if (first) Modifier.focusRequester(entry.firstRow) else Modifier),
                    )
                }
            }
        }
        if (flow.profiles.size > 1) {
            Text(stringResource(R.string.snapshots_import_into_profile), style = ThorSmTheme.type.label, color = colors.textSecondary)
            if (flow.profile == null) Text(stringResource(R.string.snapshots_import_pick_profile), style = ThorSmTheme.type.body, color = colors.warning)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                flow.profiles.forEachIndexed { index, profile ->
                    val first = index == 0 && entryControl == ImportEntry.PROFILE
                    ChoiceChip(
                        profileLabel(profile), profile.id == flow.profile, { onIntent(SnapshotsIntent.ImportPickProfile(profile.id)) },
                        Modifier.testTag(SnapshotsTags.importProfile(profile.id)).then(if (first) Modifier.focusRequester(entry.firstRow) else Modifier),
                    )
                }
            }
        }
    }
}

/** A profile's name, or the first characters of its user id when it has none. */
private fun profileLabel(profile: ImportProfile): String = profile.name ?: profile.id.take(PROFILE_ID_SHOWN)

/**
 * A game's name: the file's, else the one this device's games list gives the key (for the target app, then the one it
 * came from), "Shared system data" for the shared key; null when none is known (the key shows).
 */
@Composable
private fun importGameName(state: SnapshotsUiState, flow: ImportFlow, game: ImportGame): String? {
    game.name?.let { return it }
    val apps = listOfNotNull(flow.target, flow.source).mapNotNull { id -> state.emulators.firstOrNull { it.id == id } }
    if (apps.any { it.sharedKey == game.key }) return stringResource(R.string.games_shared)
    return apps.firstNotNullOfOrNull { it.gameNames[game.key] }
}

/** One game the snapshot holds, by [name] (its key when null), focusable so the D-pad can scroll a long list. */
@Composable
private fun ImportGameRow(game: ImportGame, name: String?, onLeaveLeft: () -> Unit, modifier: Modifier = Modifier) {
    BrowserRow(onActivate = {}, onFocused = {}, onLeaveLeft = onLeaveLeft, tall = false, modifier = modifier) {
        Text(
            name ?: game.key,
            style = if (name == null) ThorSmTheme.type.mono else ThorSmTheme.type.subtitle,
            color = ThorSmTheme.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private const val PROFILE_ID_SHOWN = 8
private const val SUMMARY = "\u0000summary"
private const val CHOICES = "\u0000choices"
private const val FOOTER = "\u0000footer"

/** Sample Import flows for @Preview functions only: Eden saves from another Thor. */
internal object PreviewImport {
    private const val NOW_MS = 1_796_874_045_000L
    private const val DAY_MS = 86_400_000L
    private val eden = WatchedEmulator("eden", "dev.eden.eden_emulator", "Eden")
    private val nightly = WatchedEmulator("eden_nightly", "dev.eden.eden_nightly", "Eden Nightly")

    val files = listOf(
        ImportFile("eden_2026-12-09_222144.savescript.tar", "/sdcard/Download/SaveScript-export/eden_2026-12-09_222144.savescript.tar", 28_650_000, NOW_MS, true),
        ImportFile("dolphin_2026-12-01_120000.savescript.tar", "/sdcard/Download/dolphin_2026-12-01_120000.savescript.tar", 3_046_120, NOW_MS - 3 * DAY_MS, false),
    )
    val state = SnapshotsUiState(available = true, folder = "0.1.6", open = true, listed = true, transferable = true, copyApps = listOf(eden, nightly))
    val fileFlow = ImportFlow().withFiles(files)

    private val plan = TransferResult(
        1_796_874_045, "0.1.6", TransferKind.IMPORT, TransferState.PLAN,
        source = ImportSource("eden", "dev.eden.eden_emulator", "2026-12-09_222144", 1_796_872_904, "0.1.6"),
        targets = listOf(ImportTarget("eden", ImportTargetState.OK), ImportTarget("eden_nightly", ImportTargetState.NEEDS_AS)),
        profiles = listOf(ImportProfile("0123456789ABCDEF0123456789ABCDEF", "Brian"), ImportProfile("FEDCBA9876543210FEDCBA9876543210", null)),
        games = listOf(ImportGame("0100F2C0115B6000", "The Legend of Zelda: Tears of the Kingdom"), ImportGame("010028600EBDA000", null)),
    )
    private val picked = fileFlow.pickingFile(files.first())
    val review = picked.withPlan(requireNotNull(picked.planRequest()), ImportPlanState.Ready(plan))
    val refused = picked.withPlan(
        requireNotNull(picked.planRequest()),
        ImportPlanState.Ready(plan.copy(targets = listOf(ImportTarget("eden", ImportTargetState.REFUSED)), profiles = emptyList())),
    )
}

@CopyPreviews
@Composable
private fun ImportReviewPreview() {
    PreviewSurface { ImportPane(PreviewImport.state, PreviewImport.review, onIntent = {}, onLeaveLeft = {}) }
}

@CopyLargeFontPreviews
@Composable
private fun ImportReviewLargeFontPreview() {
    PreviewSurface { ImportPane(PreviewImport.state, PreviewImport.review, onIntent = {}, onLeaveLeft = {}) }
}

@CopyPreviews
@Composable
private fun ImportReviewRefusedPreview() {
    PreviewSurface { ImportPane(PreviewImport.state, PreviewImport.refused, onIntent = {}, onLeaveLeft = {}) }
}
