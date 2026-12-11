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
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.games.containerLabel
import jr.brian.thorsm.data.snapshots.CopyRequest
import jr.brian.thorsm.data.snapshots.CopyState
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotsData
import jr.brian.thorsm.data.snapshots.SnapshotsRead
import jr.brian.thorsm.data.snapshots.SnapshotsRepository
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
) : ViewModel() {
    private val controller: SnapshotsController? = repositories.get(profileId).let { services ->
        services.snapshots?.let { SnapshotsController(ServicesSnapshotsSource(services, it, labels), focus, viewModelScope) }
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
