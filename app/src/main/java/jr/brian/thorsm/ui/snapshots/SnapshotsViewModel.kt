package jr.brian.thorsm.ui.snapshots

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ProfileServices
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.games.containerLabel
import jr.brian.thorsm.data.snapshots.CopyRequest
import jr.brian.thorsm.data.snapshots.CopyState
import jr.brian.thorsm.data.snapshots.DocumentCopier
import jr.brian.thorsm.data.snapshots.ExportRequest
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.data.snapshots.ImportRequest
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotsData
import jr.brian.thorsm.data.snapshots.SnapshotsRead
import jr.brian.thorsm.data.snapshots.SnapshotsRepository
import jr.brian.thorsm.data.snapshots.TransferResult
import jr.brian.thorsm.data.snapshots.TransferState
import jr.brian.thorsm.ui.tools.GameRow
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.containerNames
import jr.brian.thorsm.ui.tools.named
import jr.brian.thorsm.ui.tools.states
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One script's snapshot browser, shared by Active and Tools ([SnapshotsController] does the work). For a script without
 * snapshots the state stays unavailable and intents do nothing.
 */
@HiltViewModel(assistedFactory = SnapshotsViewModel.Factory::class)
class SnapshotsViewModel @AssistedInject constructor(
    @Assisted profileId: String,
    repositories: ScriptRepositories,
    labels: AppLabels,
    focus: SnapshotsFocusStore,
    copier: DocumentCopier,
) : ViewModel() {
    private val controller: SnapshotsController? = repositories.get(profileId).let { services ->
        services.snapshots?.let { SnapshotsController(ServicesSnapshotsSource(services, it, labels, copier), focus, viewModelScope) }
    }

    val state: StateFlow<SnapshotsUiState> = controller?.state ?: MutableStateFlow(SnapshotsUiState()).asStateFlow()

    fun onIntent(intent: SnapshotsIntent) {
        controller?.onIntent(intent)
    }

    override fun onCleared() {
        controller?.cleared()
    }

    @AssistedFactory
    interface Factory {
        fun create(profileId: String): SnapshotsViewModel
    }
}

/** A script's snapshots for the browser, from its [services]. */
class ServicesSnapshotsSource(
    private val services: ProfileServices,
    private val repository: SnapshotsRepository,
    private val labels: AppLabels,
    private val copier: DocumentCopier,
) : SnapshotsSource {
    override val scripts: StateFlow<ScriptSnapshot> = services.scripts.state
    override val restoreCommandId: String = repository.spec.restoreCommandId
    override val sharedKey: String? = services.profile.games?.sharedKey

    override suspend fun read(folder: String): SnapshotsData = repository.read(folder)

    override suspend fun refresh(folder: String, quiet: Boolean): SnapshotsRead = repository.refresh(folder, quiet)

    override suspend fun restore(folder: String, snapshot: Snapshot): CommandOutcome? = repository.restore(folder, snapshot)

    override suspend fun emulators(folder: String): Map<String, WatchedEmulator> {
        val items = services.folders.watchList(folder)?.items.orEmpty()
        val names = labels.installed(items.map { it.packageName }.distinct()).associate { it.packageName to it.label }
        return items.named(names).associateBy { it.id }
    }

    override fun clearOutcome() {
        services.scripts.clearOutcome()
    }

    override val pcEmulators: Set<String> = services.profile.games?.pcEmulators.orEmpty()

    override suspend fun copyContainers(folder: String, request: CopyRequest): CopyContainers {
        val read = repository.planMove(folder, request)
        val plan = read.plan ?: return CopyContainers.Failed(read.error ?: UiText.Res(R.string.copy_save_no_answer))
        plan.refusal?.let { return CopyContainers.Failed(UiText.Raw(it.message)) }
        val names = containerNames(gameRows(folder, request.targetEmulator))
        val containers = plan.containers.map { CopyContainer(it.id, names[it.id] ?: containerLabel(it.id), it.hasGame) }
        return CopyContainers.Ready(containers.sortedWith(compareBy<CopyContainer> { !it.hasGame }.thenBy { it.id }))
    }

    override suspend fun planCopy(folder: String, request: CopyRequest): CopyPlanState {
        val read = repository.planMove(folder, request)
        return read.plan?.let { CopyPlanState.Ready(it) } ?: CopyPlanState.Failed(read.error ?: UiText.Res(R.string.copy_save_no_answer))
    }

    override suspend fun copy(folder: String, request: CopyRequest): CopyRun {
        val read = repository.move(folder, request)
        val plan = read.plan ?: return CopyRun.Failed(read.error ?: UiText.Res(R.string.copy_save_no_answer), safetyTaken = false)
        val refusal = plan.refusal
        return if (plan.state == CopyState.DONE && refusal == null) {
            CopyRun.Copied(plan.totalFiles)
        } else {
            val reason = refusal?.message?.takeIf { it.isNotEmpty() }?.let { UiText.Raw(it) } ?: UiText.Res(R.string.copy_save_no_answer)
            CopyRun.Failed(reason, safetyTaken = plan.preSnapshot != null)
        }
    }

    override val transferable: Boolean = repository.canTransfer

    override suspend fun export(folder: String, snapshot: Snapshot): ExportResult {
        val read = repository.export(folder, ExportRequest(snapshot.emulator, snapshot.id))
        val result = read.result ?: return ExportResult.Failed(read.error ?: UiText.Res(R.string.snapshots_transfer_no_answer))
        val file = result.file
        if (!result.succeeded || file == null) return ExportResult.Failed(failureOf(result))
        return ExportResult.Done(file.path, file.bytes, repository.exportedFile(file.path))
    }

    override suspend fun importFiles(): List<ImportFile> = repository.importFiles()

    override suspend fun copyDocument(uri: String): ImportFile? = copier.copy(uri, services.folders.download).getOrNull()

    override suspend fun planImport(folder: String, request: ImportRequest): ImportPlanState {
        val read = repository.planImport(folder, request)
        val result = read.result ?: return ImportPlanState.Failed(read.error ?: UiText.Res(R.string.snapshots_transfer_no_answer))
        // A failure without a reason can't be offered as a plan.
        if (result.state == TransferState.FAILED && result.error == null) return ImportPlanState.Failed(failureOf(result))
        return ImportPlanState.Ready(result)
    }

    override suspend fun importSnapshot(folder: String, request: ImportRequest): ImportRun {
        val read = repository.importSnapshot(folder, request)
        val result = read.result ?: return ImportRun.Failed(read.error ?: UiText.Res(R.string.snapshots_transfer_no_answer))
        val added = result.imported
        return if (result.succeeded && added != null) ImportRun.Done(added.emulator, added.id) else ImportRun.Failed(failureOf(result))
    }

    override val appsAvailable: Boolean = services.appBackups != null

    override val appRestoreCommandId: String? = services.appBackups?.restoreCommandId

    override suspend fun appsInfo(folder: String, packages: Set<String>): AppsInfo {
        val apps = services.appBackups ?: return AppsInfo()
        return AppsInfo(supported = apps.supported(folder), keep = apps.keep(folder), installed = labels.installedApps(packages))
    }

    override suspend fun restoreApp(folder: String, backup: AppBackup): CommandOutcome? = services.appBackups?.restore(folder, backup)

    /** Why [result] didn't go through: its error's reason, else that SaveScript didn't say. */
    private fun failureOf(result: TransferResult): UiText =
        result.error?.let(::transferReason) ?: UiText.Res(R.string.snapshots_transfer_no_answer)

    /** [emulator]'s games in [folder]'s games list, to name its containers the way the games picker does. */
    private suspend fun gameRows(folder: String, emulator: String): List<GameRow> {
        val games = services.games ?: return emptyList()
        return try {
            games.read(folder, named = true).states()[emulator]?.rows.orEmpty()
        } catch (e: IOException) {
            AppLog.w(TAG, e) { "cannot read the games of $folder" }
            emptyList()
        }
    }

    private companion object {
        const val TAG = "SnapshotsSource"
    }
}

/** The open snapshot browser's focus for the bottom screen ([panel]); null while no browser is on screen. */
@Singleton
class SnapshotsFocusStore @Inject constructor() {
    private val _panel = MutableStateFlow<SnapshotsPanelState?>(null)
    val panel: StateFlow<SnapshotsPanelState?> = _panel.asStateFlow()

    fun show(panel: SnapshotsPanelState?) {
        _panel.value = panel
    }
}

/** The bottom screen's view of [SnapshotsFocusStore]. */
@HiltViewModel
class SnapshotsPanelViewModel @Inject constructor(store: SnapshotsFocusStore) : ViewModel() {
    val panel: StateFlow<SnapshotsPanelState?> = store.panel
}
