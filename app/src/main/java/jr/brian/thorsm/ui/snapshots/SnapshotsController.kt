package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.games.containerLabel
import jr.brian.thorsm.data.snapshots.CopyRequest
import jr.brian.thorsm.data.snapshots.EXPORT_SUFFIX
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.data.snapshots.ImportRequest
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotsData
import jr.brian.thorsm.data.snapshots.SnapshotsRead
import jr.brian.thorsm.ui.tools.WatchedEmulator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SnapshotsIntent {
    /** Opens the browser on the emulators and makes the list again. */
    data object Open : SnapshotsIntent
    data object Refresh : SnapshotsIntent
    data object Close : SnapshotsIntent

    /** B: closes the confirmation, else goes back to the emulators, else closes the browser. */
    data object Back : SnapshotsIntent
    data class SelectEmulator(val emulator: String) : SnapshotsIntent
    data class FocusEmulator(val emulator: String) : SnapshotsIntent
    data class FocusSnapshot(val id: String) : SnapshotsIntent

    /** Opens the confirmation for one of the selected emulator's snapshots. Ignored while something runs. */
    data class AskRestore(val id: String) : SnapshotsIntent
    data object CancelRestore : SnapshotsIntent

    /** Puts the confirmed snapshot back, then makes the list again. */
    data object ConfirmRestore : SnapshotsIntent
    data object DismissOutcome : SnapshotsIntent

    /** The pane came on screen or left it (another section). */
    data class PaneShown(val shown: Boolean) : SnapshotsIntent

    /** The emulator row that the snapshots closed back to has focus again. */
    data object FocusReturned : SnapshotsIntent

    /** X on a PC emulator's snapshot: opens Copy save to… for it. */
    data class OpenCopy(val id: String) : SnapshotsIntent
    data class CopyPickGame(val key: String) : SnapshotsIntent
    data class CopyPickApp(val emulator: String) : SnapshotsIntent
    data class CopyPickContainer(val container: String) : SnapshotsIntent

    /** The target's profile folder the files go into, when the plan says the profiles differ. */
    data class CopyPickProfile(val profile: String) : SnapshotsIntent

    /** Start on the review: opens the confirmation. Ignored until the plan allows it or while something runs. */
    data object AskCopy : SnapshotsIntent
    data object CancelCopy : SnapshotsIntent

    /** Runs the confirmed copy, then makes the list again (the copy added a safety snapshot). */
    data object ConfirmCopy : SnapshotsIntent
    data object DismissCopyResult : SnapshotsIntent

    /** Select on a snapshot, or Export in the restore dialog: exports it to Download/SaveScript-export. */
    data class Export(val id: String) : SnapshotsIntent
    data object DismissExport : SnapshotsIntent

    /** Import in the emulators' header: opens Import and looks for export files. */
    data object OpenImport : SnapshotsIntent
    data class ImportFocusFile(val path: String) : SnapshotsIntent

    /** A file from Import's list: SaveScript's dry run for it. */
    data class ImportPickFile(val path: String) : SnapshotsIntent

    /**
     * A document from the system picker: [localPath] as the root shell names it when it's in this device's storage;
     * null (Drive, an SD card) copies [uri] into Download/SaveScript-export first.
     */
    data class ImportPickDocument(val uri: String, val localPath: String?) : SnapshotsIntent
    data class ImportPickTarget(val emulator: String) : SnapshotsIntent
    data class ImportPickProfile(val profile: String) : SnapshotsIntent

    /** Import (or Start) on the review: adds the snapshot, then opens its emulator with it focused. */
    data object ConfirmImport : SnapshotsIntent
    data object DismissImportResult : SnapshotsIntent

    /** The snapshot row [SnapshotsUiState.focusSnapshot] names has focus. */
    data object SnapshotFocusDone : SnapshotsIntent

    /** A on an app row: opens its backups. */
    data class SelectApp(val packageName: String) : SnapshotsIntent
    data class FocusApp(val packageName: String) : SnapshotsIntent
    data class FocusAppBackup(val id: String) : SnapshotsIntent

    /** Opens the confirmation for one of the selected app's backups. Ignored while something runs. */
    data class AskAppRestore(val id: String) : SnapshotsIntent
    data object CancelAppRestore : SnapshotsIntent

    /** Puts the confirmed app backup back, then makes the list again. */
    data object ConfirmAppRestore : SnapshotsIntent
}

/** What the snapshot browser needs from a script ([ServicesSnapshotsSource] in the app); a test passes its own. */
interface SnapshotsSource {
    /** The script's shared state: the version the screens act on, whether a command runs, root, and the last result. */
    val scripts: StateFlow<ScriptSnapshot>

    /** The restore command's id, to tell its results from other commands'. */
    val restoreCommandId: String

    /** The key of an emulator's shared system data in a games line; null when the script has no games choice. */
    val sharedKey: String?

    suspend fun read(folder: String): SnapshotsData
    suspend fun refresh(folder: String, quiet: Boolean): SnapshotsRead
    suspend fun restore(folder: String, snapshot: Snapshot): CommandOutcome?

    /** [folder]'s watch list by id, named after the apps installed here. */
    suspend fun emulators(folder: String): Map<String, WatchedEmulator>
    fun clearOutcome()

    /** The emulators that run PC games in Wine containers; empty when the script has none. */
    val pcEmulators: Set<String>

    /** The target app's containers for [request] (no target container yet), those that already have the game first. */
    suspend fun copyContainers(folder: String, request: CopyRequest): CopyContainers

    /** SaveScript's dry run of [request]: what it would write, its warnings, or why it won't. */
    suspend fun planCopy(folder: String, request: CopyRequest): CopyPlanState

    /** Runs [request]: SaveScript closes the target app, takes a safety snapshot and copies. */
    suspend fun copy(folder: String, request: CopyRequest): CopyRun

    /** The script can export and import snapshots. */
    val transferable: Boolean

    /** Exports [snapshot] to Download/SaveScript-export. */
    suspend fun export(folder: String, snapshot: Snapshot): ExportResult

    /** The export files in Download/SaveScript-export and Download, newest first. */
    suspend fun importFiles(): List<ImportFile>

    /** Copies the picked document [uri] into Download/SaveScript-export; null when it couldn't be copied. */
    suspend fun copyDocument(uri: String): ImportFile?

    /** SaveScript's dry run of [request]: the snapshot, the apps it can go to and their profiles, or why it won't. */
    suspend fun planImport(folder: String, request: ImportRequest): ImportPlanState

    /** Runs [request]: SaveScript adds the snapshot to this device's backups. */
    suspend fun importSnapshot(folder: String, request: ImportRequest): ImportRun

    /** The script has whole app backups. */
    val appsAvailable: Boolean

    /** The app restore command's id, to tell its results from other commands'; null without app backups. */
    val appRestoreCommandId: String?

    /** Whether [folder]'s version has app backups, how many it keeps, and which of [packages] are installed here. */
    suspend fun appsInfo(folder: String, packages: Set<String>): AppsInfo

    /** Puts [backup] back and waits for it; its result goes on every screen. */
    suspend fun restoreApp(folder: String, backup: AppBackup): CommandOutcome?
}

/**
 * The snapshot browser's flows, apart from the ViewModel so they can be tested: reads the target version's last list
 * when the version changes, makes it again when the browser opens or Refresh is pressed, and runs the confirmed
 * restore, then makes the list again quietly. The bottom screen follows the pane through [focus].
 */
class SnapshotsController(
    private val source: SnapshotsSource,
    private val focus: SnapshotsFocusStore,
    private val scope: CoroutineScope,
    started: SharingStarted = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
) {
    private val browser = MutableStateFlow(
        SnapshotsBrowser(
            sharedKey = source.sharedKey, pcEmulators = source.pcEmulators, transferable = source.transferable, appsAvailable = source.appsAvailable,
        ),
    )

    val state: StateFlow<SnapshotsUiState> = combine(source.scripts, browser, ::uiState)
        .stateIn(scope, started, uiState(source.scripts.value, browser.value))

    init {
        scope.launch {
            source.scripts.map { it.targetFolder }.distinctUntilChanged().collect { folder ->
                browser.update { it.forFolder(folder) }
                folder?.let { load(it) }
            }
        }
        scope.launch {
            browser.map { it.panelState() }.distinctUntilChanged().collect { focus.show(it) }
        }
    }

    fun onIntent(intent: SnapshotsIntent) {
        when (intent) {
            SnapshotsIntent.Open -> {
                browser.update { it.opened() }
                refresh(quiet = false)
            }
            SnapshotsIntent.Refresh -> refresh(quiet = false)
            SnapshotsIntent.Close -> browser.update { it.closed() }
            SnapshotsIntent.Back -> browser.update { it.back() }
            is SnapshotsIntent.SelectEmulator -> browser.update { it.selecting(intent.emulator) }
            is SnapshotsIntent.FocusEmulator -> browser.update { it.copy(focusedEmulator = intent.emulator, focusedApp = null) }
            is SnapshotsIntent.FocusSnapshot -> browser.update { it.copy(focused = intent.id) }
            is SnapshotsIntent.AskRestore -> if (current().canRestore) browser.update { it.asking(intent.id) }
            SnapshotsIntent.CancelRestore -> browser.update { it.copy(confirm = null) }
            SnapshotsIntent.ConfirmRestore -> confirmRestore()
            SnapshotsIntent.DismissOutcome -> source.clearOutcome()
            is SnapshotsIntent.PaneShown -> browser.update { it.copy(shown = intent.shown) }
            SnapshotsIntent.FocusReturned -> browser.update { it.copy(focusBack = null) }
            is SnapshotsIntent.OpenCopy -> if (current().canCopy) browser.update { it.copying(intent.id) }
            is SnapshotsIntent.CopyPickGame -> updateCopy { it.pickingGame(intent.key) }
            is SnapshotsIntent.CopyPickApp -> pickApp(intent.emulator)
            is SnapshotsIntent.CopyPickContainer -> pickContainer(intent.container)
            is SnapshotsIntent.CopyPickProfile -> updateCopy { it.copy(profile = intent.profile) }
            SnapshotsIntent.AskCopy -> if (current().canCopy) updateCopy { if (it.canStart) it.copy(confirm = true) else it }
            SnapshotsIntent.CancelCopy -> updateCopy { it.copy(confirm = false) }
            SnapshotsIntent.ConfirmCopy -> confirmCopy()
            SnapshotsIntent.DismissCopyResult -> browser.update { it.copy(copyResult = null) }
            is SnapshotsIntent.SelectApp -> browser.update { it.selectingApp(intent.packageName) }
            is SnapshotsIntent.FocusApp -> browser.update { it.copy(focusedApp = intent.packageName, focusedEmulator = null) }
            is SnapshotsIntent.FocusAppBackup -> browser.update { it.copy(focusedAppBackup = intent.id) }
            is SnapshotsIntent.AskAppRestore -> if (current().canRestore) browser.update { it.askingAppRestore(intent.id) }
            SnapshotsIntent.CancelAppRestore -> browser.update { it.copy(confirmApp = null) }
            SnapshotsIntent.ConfirmAppRestore -> confirmAppRestore()
            else -> onTransferIntent(intent)
        }
    }

    /** Puts the confirmed app backup back, then makes the list again (it may hold the backup taken first). */
    private fun confirmAppRestore() {
        val asked = browser.value
        val folder = asked.folder ?: return
        val backup = asked.app(asked.selectedApp)?.backup(asked.confirmApp) ?: return
        if (!current().canRestore) {
            browser.update { it.copy(confirmApp = null) }
            return
        }
        browser.update { it.copy(confirmApp = null, restoringApp = backup) }
        scope.launch {
            try {
                source.restoreApp(folder, backup)
            } finally {
                browser.update { it.copy(restoringApp = null) }
            }
            refresh(quiet = true)
        }
    }

    private fun onTransferIntent(intent: SnapshotsIntent) {
        when (intent) {
            is SnapshotsIntent.Export -> export(intent.id)
            SnapshotsIntent.DismissExport -> browser.update { it.copy(exportResult = null) }
            SnapshotsIntent.OpenImport -> openImport()
            is SnapshotsIntent.ImportFocusFile -> browser.update { it.copy(importFocused = intent.path) }
            is SnapshotsIntent.ImportPickFile -> if (browser.value.import?.copying == false) {
                val files = (browser.value.import?.files as? ImportFiles.Ready)?.files.orEmpty()
                files.firstOrNull { it.path == intent.path }?.let(::pickFile)
            }
            is SnapshotsIntent.ImportPickDocument -> pickDocument(intent.uri, intent.localPath)
            is SnapshotsIntent.ImportPickTarget -> {
                updateImport { it.pickingTarget(intent.emulator) }
                if (browser.value.import?.plan == ImportPlanState.Loading) planImport()
            }
            is SnapshotsIntent.ImportPickProfile -> updateImport { it.pickingProfile(intent.profile) }
            SnapshotsIntent.ConfirmImport -> confirmImport()
            SnapshotsIntent.DismissImportResult -> browser.update { it.copy(importResult = null) }
            SnapshotsIntent.SnapshotFocusDone -> browser.update { it.copy(focusSnapshot = null) }
            else -> Unit
        }
    }

    private fun updateImport(change: (ImportFlow) -> ImportFlow) {
        browser.update { b -> b.import?.let { b.copy(import = change(it)) } ?: b }
    }

    /** Exports one of the selected emulator's snapshots; the restore confirmation closes. Ignored while something runs. */
    private fun export(id: String) {
        val asked = browser.value
        val folder = asked.folder ?: return
        val snapshot = asked.emulator(asked.selected)?.snapshot(id) ?: return
        if (!current().canTransfer) return
        browser.update { it.copy(confirm = null, exporting = snapshot, exportResult = null) }
        scope.launch {
            val result = try {
                source.export(folder, snapshot)
            } finally {
                browser.update { it.copy(exporting = null) }
            }
            browser.update { it.copy(exportResult = result) }
        }
    }

    private fun openImport() {
        if (!current().canTransfer) return
        browser.update { it.openingImport() }
        scope.launch {
            val files = source.importFiles()
            updateImport { it.withFiles(files) }
        }
    }

    private fun pickFile(file: ImportFile) {
        updateImport { it.pickingFile(file) }
        planImport()
    }

    /**
     * A document from the system picker: in this device's storage, its dry run; elsewhere (Drive, an SD card), copied
     * into Download/SaveScript-export first. Ignored while a copy runs.
     */
    private fun pickDocument(uri: String, localPath: String?) {
        if (browser.value.import?.copying != false) return
        if (localPath != null) {
            if (localPath.endsWith(EXPORT_SUFFIX)) {
                pickFile(ImportFile(localPath.substringAfterLast('/'), localPath, bytes = 0, modifiedMs = 0, inExportFolder = false))
            } else {
                updateImport { it.withPickError(UiText.Res(R.string.snapshots_transfer_error_bad_file)) }
            }
            return
        }
        updateImport { it.copyingDocument() }
        scope.launch {
            val copied = source.copyDocument(uri)
            if (copied == null) {
                updateImport { it.withPickError(UiText.Res(R.string.snapshots_import_copy_failed)) }
                return@launch
            }
            // The copy is in the export folder now: list it with the others, then plan it.
            val files = source.importFiles()
            updateImport { it.withFiles(files).copy(copying = false) }
            pickFile(copied)
        }
    }

    /**
     * Asks SaveScript what importing the picked file would do. When the answer picks a related app on its own (the
     * only one it can go to), it's asked again for that app, once.
     */
    private fun planImport(again: Boolean = true) {
        val folder = browser.value.folder ?: return
        val request = browser.value.import?.planRequest() ?: return
        scope.launch {
            val plan = source.planImport(folder, request)
            updateImport { it.withPlan(request, plan) }
            if (again && browser.value.import?.needsReplan == true) {
                updateImport { it.copy(plan = ImportPlanState.Loading) }
                planImport(again = false)
            }
        }
    }

    /** Runs the import, back on the emulators; once it's in, its emulator opens with it focused. */
    private fun confirmImport() {
        val asked = browser.value
        val folder = asked.folder ?: return
        val flow = asked.import ?: return
        val request = flow.request() ?: return
        if (!flow.canImport || !current().canTransfer) return
        val from = flow.result?.source?.emulator ?: flow.target.orEmpty()
        browser.update { it.copy(import = null, importFocused = null, importing = from, importResult = null, focusBack = IMPORT_FOCUS) }
        scope.launch {
            val run = try {
                source.importSnapshot(folder, request)
            } finally {
                browser.update { it.copy(importing = null) }
            }
            when (run) {
                is ImportRun.Failed -> browser.update { it.copy(importResult = ImportResult.Failed(run.reason)) }
                is ImportRun.Done -> {
                    browser.update { it.copy(importResult = ImportResult.Done(run.emulator, run.snapshot)) }
                    remake(folder, quiet = true)
                    browser.update { b ->
                        val opened = b.selecting(run.emulator)
                        if (opened.emulator(run.emulator)?.snapshot(run.snapshot) == null) opened else opened.copy(focusSnapshot = run.snapshot)
                    }
                }
            }
        }
    }

    private fun updateCopy(change: (CopyFlow) -> CopyFlow) {
        browser.update { b -> b.copy?.let { b.copy(copy = change(it)) } ?: b }
    }

    /** Picks the target app and reads its containers; the game's own container is left out of its own app's. */
    private fun pickApp(emulator: String) {
        val folder = browser.value.folder ?: return
        val flow = browser.value.copy ?: return
        val game = flow.chosenGame ?: return
        val request = flow.containersRequest(emulator) ?: return
        updateCopy { it.pickingApp(emulator) }
        scope.launch {
            val containers = when (val read = source.copyContainers(folder, request)) {
                is CopyContainers.Ready -> CopyContainers.Ready(read.containers.filter { emulator != flow.source || it.id != game.location.container })
                else -> read
            }
            updateCopy { it.withContainers(emulator, containers) }
        }
    }

    /** Picks the target container and asks SaveScript what the copy would do. */
    private fun pickContainer(container: String) {
        val folder = browser.value.folder ?: return
        updateCopy { it.pickingContainer(container) }
        val request = browser.value.copy?.request() ?: return
        scope.launch {
            val plan = source.planCopy(folder, request)
            updateCopy { it.withPlan(request, plan) }
        }
    }

    private fun confirmCopy() {
        val asked = browser.value
        val folder = asked.folder ?: return
        val flow = asked.copy ?: return
        val request = flow.request() ?: return
        if (!current().canCopy || !flow.canStart) {
            updateCopy { it.copy(confirm = false) }
            return
        }
        val app = asked.names[request.targetEmulator]
        browser.update { it.copy(copy = null, copying = request, copyResult = null) }
        scope.launch {
            val run = try {
                source.copy(folder, request)
            } finally {
                browser.update { it.copy(copying = null) }
            }
            val label = (flow.containers as? CopyContainers.Ready)?.containers?.firstOrNull { it.id == request.targetContainer }?.label
                ?: containerLabel(request.targetContainer.orEmpty())
            val result = when (run) {
                is CopyRun.Copied -> CopyResult.Done(run.files, app?.name ?: request.targetEmulator, label)
                is CopyRun.Failed -> CopyResult.Failed(run.reason, run.safetyTaken)
            }
            browser.update { it.copy(copyResult = result) }
            // The copy added a safety snapshot of the target: show it.
            refresh(quiet = true)
        }
    }

    /** The bottom screen stops following a pane that's gone with its ViewModel. */
    fun cleared() {
        focus.show(null)
    }

    private fun uiState(scripts: ScriptSnapshot, browser: SnapshotsBrowser): SnapshotsUiState = browser.uiState(
        busy = scripts.busy != null,
        rootMissing = scripts.rootAvailable == false,
        outcome = scripts.lastOutcome?.takeIf {
            (it.command.id == source.restoreCommandId || it.command.id == source.appRestoreCommandId) && it.folder == browser.folder
        },
        longRun = scripts.longRun,
    )

    /** The state now, whether or not a screen collects [state]. */
    private fun current(): SnapshotsUiState = uiState(source.scripts.value, browser.value)

    /** Reads [folder]'s last list, without making it again. */
    private suspend fun load(folder: String) {
        val names = source.emulators(folder)
        val data = source.read(folder)
        val apps = appsInfo(folder, data)
        browser.update { b -> if (b.folder == folder && !b.loading) b.copy(names = names).withData(data, b.error, apps) else b }
    }

    /** What the browser shows about [data]'s app backups; nothing to look up for a script without them. */
    private suspend fun appsInfo(folder: String, data: SnapshotsData): AppsInfo =
        if (source.appsAvailable) source.appsInfo(folder, data.appBackups.mapTo(mutableSetOf()) { it.packageName }) else AppsInfo()

    /** Makes the list again and reads it; ignored while it's already being made. */
    private fun refresh(quiet: Boolean) {
        val folder = browser.value.folder ?: return
        if (browser.value.loading) return
        scope.launch { remake(folder, quiet) }
    }

    /** Makes [folder]'s list again and reads it, waiting for it. */
    private suspend fun remake(folder: String, quiet: Boolean) {
        browser.update { it.copy(loading = true, error = null) }
        val names = source.emulators(folder)
        val read = source.refresh(folder, quiet)
        val apps = appsInfo(folder, read.data)
        browser.update { b -> if (b.folder == folder) b.copy(names = names).withData(read.data, read.error, apps) else b.copy(loading = false) }
    }

    private fun confirmRestore() {
        val asked = browser.value
        val folder = asked.folder ?: return
        val snapshot = asked.emulator(asked.selected)?.snapshot(asked.confirm) ?: return
        if (!current().canRestore) {
            browser.update { it.copy(confirm = null) }
            return
        }
        browser.update { it.copy(confirm = null, restoring = snapshot) }
        scope.launch {
            try {
                source.restore(folder, snapshot)
            } finally {
                browser.update { it.copy(restoring = null) }
            }
            // The restore added a pre-restore snapshot: show it. Quietly, so the restore's result stays on screen.
            refresh(quiet = true)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
