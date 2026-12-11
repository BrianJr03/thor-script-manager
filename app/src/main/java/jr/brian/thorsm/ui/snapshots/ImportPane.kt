package jr.brian.thorsm.ui.snapshots

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.snapshots.EXPORT_SUFFIX
import jr.brian.thorsm.data.snapshots.ExportFiles
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.formatDate
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.EmulatorIcon
import jr.brian.thorsm.ui.tools.ListEntryFocus
import jr.brian.thorsm.ui.tools.ListEntryFocusEffect
import jr.brian.thorsm.ui.tools.LocalDetailsOnBottomScreen
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.formatBytes
import jr.brian.thorsm.ui.tools.rememberListEntryFocus
import java.time.Instant

/**
 * Import, in place of the emulators: pick an exported snapshot (from Download, or the system picker), then review what
 * SaveScript would add and where. Import (or Start) on the review runs it; it only adds a snapshot, so there's no
 * second question. B goes back a step, then to the Import button; Left goes to the rail.
 */
@Composable
fun ImportPane(
    state: SnapshotsUiState,
    flow: ImportFlow,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val startToImport = Modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.ButtonStart || flow.step != ImportStep.REVIEW) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) onIntent(SnapshotsIntent.ConfirmImport)
        true
    }
    Column(modifier.fillMaxSize().then(startToImport), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        // Its own list per step, so each starts at the top with its first control focused.
        key(flow.step) {
            ImportStepList(state, flow, onIntent, onLeaveLeft, Modifier.weight(1f).fillMaxWidth())
        }
        GamepadHints(importHints(flow.step))
    }
}

/** The step's header, then the files or the review. */
@Composable
private fun ImportStepList(
    state: SnapshotsUiState,
    flow: ImportFlow,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entry = rememberListEntryFocus()
    val entryControl = importEntryControl(flow)
    ListEntryFocusEffect(entry, hasRows = entryControl != null, logTag = TAG)
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        item(key = HEADER) { ImportHeader(state, flow, entry, entryControl == ImportEntry.START, onIntent) }
        when (flow.step) {
            ImportStep.FILE -> fileItems(state, flow, entry, onIntent, onLeaveLeft)
            ImportStep.REVIEW -> importReviewItems(state, flow, entry, entryControl, onIntent, onLeaveLeft)
        }
        item(key = LIST_END) { Spacer(Modifier.height(ThorSmTheme.spacing.xs)) }
    }
}

/** Where focus goes once the step has something to act on: the first thing that needs a decision. */
internal enum class ImportEntry { FILE, TARGET, PROFILE, START, GAME }

/** The step's first control to focus, or null while there's nothing past Back (still loading, or a refusal). */
internal fun importEntryControl(flow: ImportFlow): ImportEntry? = when (flow.step) {
    ImportStep.FILE -> ImportEntry.FILE.takeIf { (flow.files as? ImportFiles.Ready)?.files?.isNotEmpty() == true }
    ImportStep.REVIEW -> when {
        flow.result == null || flow.blockingError != null || flow.needsReplan -> null
        flow.candidates.size > 1 -> ImportEntry.TARGET
        flow.profiles.size > 1 -> ImportEntry.PROFILE
        flow.canImport -> ImportEntry.START
        flow.result?.games?.isNotEmpty() == true -> ImportEntry.GAME
        else -> null
    }
}

/** "Import a snapshot", the step, what it asks, and Back plus Browse files… or Import. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportHeader(
    state: SnapshotsUiState,
    flow: ImportFlow,
    entry: ListEntryFocus,
    startTakesEntry: Boolean,
    onIntent: (SnapshotsIntent) -> Unit,
) {
    val spacing = ThorSmTheme.spacing
    val picker = rememberLauncherForActivityResult(OpenDocumentInDownload()) { uri ->
        uri?.let { onIntent(SnapshotsIntent.ImportPickDocument(it.toString(), pickedPath(it))) }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        SectionHeader(
            stringResource(R.string.snapshots_import_title),
            compact = true,
            subtitle = stringResource(R.string.copy_save_step, flow.stepNumber, ImportFlow.STEPS),
        )
        Text(importPrompt(state, flow), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            ThorButton(
                stringResource(R.string.hint_back), { onIntent(SnapshotsIntent.Back) },
                entry.waitingModifier.testTag(SnapshotsTags.IMPORT_BACK), focusRequester = entry.waiting,
            )
            when (flow.step) {
                ImportStep.FILE -> ThorButton(
                    stringResource(R.string.snapshots_import_browse),
                    { launchPicker { picker.launch(arrayOf(ANY_TYPE)) } },
                    Modifier.testTag(SnapshotsTags.IMPORT_BROWSE),
                    enabled = !flow.copying,
                )
                ImportStep.REVIEW -> ThorButton(
                    stringResource(R.string.snapshots_import_start), { onIntent(SnapshotsIntent.ConfirmImport) },
                    Modifier.testTag(SnapshotsTags.IMPORT_START).then(if (startTakesEntry) Modifier.focusRequester(entry.firstRow) else Modifier),
                    kind = ButtonKind.Primary,
                    enabled = flow.canImport && state.canTransfer,
                )
            }
        }
    }
}

/** The system picker, opening in Download (where exports usually are) when the system honors the hint. */
private class OpenDocumentInDownload : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(
            DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "$PRIMARY$DOWNLOAD_DIR"),
        )
}

/** The picker can be missing on a stripped-down system; that's logged, not a crash. */
private fun launchPicker(launch: () -> Unit) {
    runCatching(launch).onFailure { AppLog.w(TAG, it) { "no document picker" } }
}

/** What the step asks, or on the review the way the snapshot goes: "Eden → Eden Nightly". */
@Composable
private fun importPrompt(state: SnapshotsUiState, flow: ImportFlow): String {
    if (flow.step == ImportStep.FILE) return stringResource(R.string.snapshots_import_pick_file)
    val source = flow.result?.source?.emulator ?: return flow.file?.name.orEmpty()
    val target = flow.target ?: return stringResource(R.string.snapshots_import_pick_target)
    return stringResource(R.string.snapshots_import_route, emulatorTitle(state, source), emulatorTitle(state, target))
}

/** The files step: looking, none found, why a picked file can't be used, then one row per file. */
private fun LazyListScope.fileItems(
    state: SnapshotsUiState,
    flow: ImportFlow,
    entry: ListEntryFocus,
    onIntent: (SnapshotsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
) {
    if (flow.copying) item(key = COPYING) { CopyNote(stringResource(R.string.snapshots_import_copying), ThorSmTheme.colors.accent) }
    flow.pickError?.let { error -> item(key = PICK_ERROR) { CopyNote(error.resolve(), ThorSmTheme.colors.danger) } }
    when (val files = flow.files) {
        ImportFiles.Loading -> item(key = NOTE) { CopyNote(stringResource(R.string.snapshots_import_scanning), ThorSmTheme.colors.accent) }
        is ImportFiles.Ready -> {
            if (files.files.isEmpty()) item(key = NOTE) { CopyNote(stringResource(R.string.snapshots_import_no_files), ThorSmTheme.colors.textSecondary) }
            itemsIndexed(files.files, key = { _, file -> file.path }) { index, file ->
                ImportFileRow(
                    file = file,
                    // The app the name starts with, when this device has it (its icon needs the package).
                    app = exportFileEmulator(file.name)?.let { id -> (state.emulators.map { it.emulator } + state.copyApps).firstOrNull { it.id == id } },
                    onPick = { onIntent(SnapshotsIntent.ImportPickFile(file.path)) },
                    onFocused = { onIntent(SnapshotsIntent.ImportFocusFile(file.path)) },
                    onLeaveLeft = onLeaveLeft,
                    modifier = Modifier.testTag(SnapshotsTags.importFile(file.path)).firstRow(index, entry),
                )
            }
        }
    }
}

/**
 * One export file: the emulator's icon when the name says which, the name without `.savescript.tar`, and its size.
 * Without a bottom screen a second line says where it is and when it was changed.
 */
@Composable
fun ImportFileRow(
    file: ImportFile,
    app: WatchedEmulator?,
    onPick: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val twoLines = !LocalDetailsOnBottomScreen.current
    BrowserRow(onPick, onFocused, onLeaveLeft, tall = twoLines, modifier = modifier) {
        app?.let { EmulatorIcon(it) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xxs)) {
            Text(file.name.removeSuffix(EXPORT_SUFFIX), style = ThorSmTheme.type.subtitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (twoLines) {
                Text(
                    stringResource(R.string.snapshots_import_file_detail, importFolderName(file), formatBytes(file.bytes), importFileDate(file)),
                    style = ThorSmTheme.type.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(formatBytes(file.bytes), style = ThorSmTheme.type.label, color = colors.textSecondary)
    }
}

/** "SaveScript-export" or "Download": the folder the file sits in. */
@Composable
internal fun importFolderName(file: ImportFile): String =
    stringResource(if (file.inExportFolder) R.string.snapshots_import_folder_export else R.string.snapshots_import_folder_download)

/** When the file was last changed, as a date; Unknown when there's no date. */
@Composable
internal fun importFileDate(file: ImportFile): String =
    file.modifiedMs.takeIf { it > 0 }?.let { formatDate(Instant.ofEpochMilli(it)) } ?: stringResource(R.string.value_unknown)

/**
 * The picked document as the root shell names it, when it's a file in internal storage: the external storage
 * provider's `primary:` ids and the Downloads provider's `raw:` ids. Null for anything else (cloud, SD card), which is copied first.
 */
internal fun pickedPath(uri: Uri): String? = runCatching {
    val id = DocumentsContract.getDocumentId(uri)
    when (uri.authority) {
        EXTERNAL_STORAGE_AUTHORITY -> id.takeIf { it.startsWith(PRIMARY) }?.let { "${VersionFolders.SHELL_DOWNLOAD.removeSuffix(DOWNLOAD_DIR)}${it.removePrefix(PRIMARY)}" }
        DOWNLOADS_AUTHORITY -> id.takeIf { it.startsWith(RAW) }?.let { ExportFiles.shellPath(it.removePrefix(RAW), VersionFolders.SHELL_DOWNLOAD) }
        else -> null
    }
}.onFailure { AppLog.w(TAG, it) { "cannot read the picked document's id" } }.getOrNull()

/** A picks, B goes back, and on the review Start imports. */
@Composable
private fun importHints(step: ImportStep): List<GamepadHint> = buildList {
    add(GamepadHint(stringResource(R.string.glyph_a), stringResource(R.string.hint_select)))
    add(GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_back)))
    if (step == ImportStep.REVIEW) add(GamepadHint(stringResource(R.string.glyph_start), stringResource(R.string.snapshots_import_start)))
}

private const val TAG = "ImportPane"
private const val ANY_TYPE = "*/*"
private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
private const val DOWNLOADS_AUTHORITY = "com.android.providers.downloads.documents"
private const val PRIMARY = "primary:"
private const val RAW = "raw:"
private const val DOWNLOAD_DIR = "Download"

// List keys of the items that aren't rows; paths and keys never hold a NUL, so they can't clash.
private const val HEADER = "\u0000header"
private const val PICK_ERROR = "\u0000pick_error"
private const val COPYING = "\u0000copying"
private const val LIST_END = "\u0000end"

@CopyPreviews
@Composable
private fun ImportFilesPreview() {
    PreviewSurface { ImportPane(PreviewImport.state, PreviewImport.fileFlow, onIntent = {}, onLeaveLeft = {}) }
}

@CopyPreviews
@Composable
private fun ImportFilesEmptyPreview() {
    PreviewSurface { ImportPane(PreviewImport.state, ImportFlow().withFiles(emptyList()), onIntent = {}, onLeaveLeft = {}) }
}

@CopyLargeFontPreviews
@Composable
private fun ImportFilesLargeFontPreview() {
    PreviewSurface { ImportPane(PreviewImport.state, PreviewImport.fileFlow, onIntent = {}, onLeaveLeft = {}) }
}
