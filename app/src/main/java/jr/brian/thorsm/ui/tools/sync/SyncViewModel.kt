package jr.brian.thorsm.ui.tools.sync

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
import jr.brian.thorsm.data.conf.SyncConf
import jr.brian.thorsm.data.games.GamesRepository
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.SyncSpec
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.root.RootShell
import jr.brian.thorsm.data.sync.SyncGroupStatus
import jr.brian.thorsm.data.sync.SyncRequest
import jr.brian.thorsm.data.sync.SyncResultParser
import jr.brian.thorsm.data.sync.SyncRun
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.named
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One script's sync groups for the Tools card ([SyncController] does the work). For a script that can't sync the state
 * stays unavailable and intents do nothing.
 */
@HiltViewModel(assistedFactory = SyncViewModel.Factory::class)
class SyncViewModel @AssistedInject constructor(
    @Assisted profileId: String,
    repositories: ScriptRepositories,
    labels: AppLabels,
    root: RootShell,
) : ViewModel() {
    private val controller: SyncController? = repositories.get(profileId).let { services ->
        val spec = services.profile.sync?.takeIf { services.profile.capabilities.syncGroups }
        val games = services.games
        if (spec != null && games != null) {
            SyncController(ServicesSyncSource(services, spec, games, labels, root), viewModelScope)
        } else {
            null
        }
    }

    val state: StateFlow<SyncUiState> = controller?.state ?: MutableStateFlow(SyncUiState()).asStateFlow()

    fun onIntent(intent: SyncIntent) {
        controller?.onIntent(intent)
    }

    @AssistedFactory
    interface Factory {
        fun create(profileId: String): SyncViewModel
    }
}

/** A script's sync groups from its [services]. */
class ServicesSyncSource(
    private val services: ProfileServices,
    override val spec: SyncSpec,
    private val gamesRepository: GamesRepository,
    private val labels: AppLabels,
    private val root: RootShell,
) : SyncSource {
    private val folders = services.folders
    private val profile = services.profile
    private val statusCommand: ScriptCommandSpec = requireNotNull(profile.syncStatusCommand(spec))
    private val requestCommand: ScriptCommandSpec = requireNotNull(profile.syncRequestCommand(spec))

    override val scripts: StateFlow<ScriptSnapshot> = services.scripts.state

    override suspend fun supported(folder: String): Boolean {
        val example = profile.config?.example?.let { folders.readFile(folder, it) }
        return SyncConf.supported(folders.settingsText(folder), example, folders.scriptVersion(folder), spec)
    }

    override suspend fun settings(folder: String): String? = folders.settingsText(folder)

    override suspend fun apps(folder: String): List<WatchedEmulator> {
        val items = folders.watchList(folder)?.items.orEmpty().filter { it.id in spec.family }
        val names = labels.installed(items.map { it.packageName }.distinct()).associate { it.packageName to it.label }
        val named = items.named(names).associateBy { it.id }
        return spec.family.map { id -> named[id] ?: WatchedEmulator(id, "", null) }
    }

    override suspend fun games(folder: String, refresh: Boolean): SyncGames {
        val last = gamesRepository.read(folder).list
        if (!refresh && last != null) return SyncGames(last.units, null)
        val read = gamesRepository.refresh(folder)
        return SyncGames(read.snapshot.list?.units.orEmpty(), read.error)
    }

    override suspend fun write(folder: String, edit: (String) -> String): UiText? =
        folders.writeSettings(folder, edit).exceptionOrNull()?.let { e ->
            AppLog.w(TAG, e) { "cannot write the sync lines in $folder" }
            UiText.Res(R.string.sync_write_failed, listOf(profile.config?.file.orEmpty(), e.message.orEmpty()))
        }

    override suspend fun status(folder: String): Map<String, SyncGroupStatus>? {
        if (services.scripts.runQuietly(folder, statusCommand) == null) return null
        val text = statusCommand.outputFile?.let { folders.readFile(folder, it) } ?: return null
        return SyncResultParser.parse(text)?.groups?.associateBy { it.id }
    }

    override suspend fun request(folder: String, id: String, source: String, force: Boolean): UiText? {
        AppLog.i(TAG) { "syncing group $id from $source with $folder (force $force)" }
        return run(folder, SyncRequest(id, source, force = force))
    }

    override suspend fun undo(folder: String, id: String): UiText? {
        AppLog.i(TAG) { "undoing the last sync of group $id with $folder" }
        return run(folder, SyncRequest.undo(id))
    }

    override suspend fun undone(folder: String): Set<String> {
        val log = services.scripts.readLog().getOrNull()?.text ?: return emptySet()
        return undoneSnapshots(log)
    }

    /**
     * Writes [request] and runs `sync request`; null when SaveScript did it, else why not: no root, the file, the command
     * failing, or savescript_sync.txt saying `failed` (its group's reason).
     */
    private suspend fun run(folder: String, request: SyncRequest): UiText? {
        if (!root.isAvailable()) return UiText.Res(R.string.sync_needs_root)
        val text = request.requestText() ?: return UiText.Res(R.string.sync_link_unavailable)
        folders.writeUserFile(folder, spec.requestFile, text).onFailure { e ->
            AppLog.w(TAG, e) { "cannot write ${spec.requestFile} in $folder" }
            return UiText.Res(R.string.sync_write_failed, listOf(spec.requestFile, e.message.orEmpty()))
        }
        when (val outcome = services.scripts.run(folder, requestCommand, interactive = true)) {
            null -> return UiText.Res(R.string.sync_needs_root)
            is CommandOutcome.Failed -> return outcome.message
            else -> Unit
        }
        // `sync request` answers in the same file as `sync status`.
        val answer = statusCommand.outputFile?.let { folders.readFile(folder, it) }?.let(SyncResultParser::parse) ?: return null
        if (answer.run != SyncRun.FAILED) return null
        val reason = answer.groups.firstOrNull { it.id == request.group }?.reason
        return reason?.let { UiText.Raw(it) } ?: UiText.Res(R.string.sync_failed_no_reason)
    }

    private companion object {
        const val TAG = "SyncSource"
    }
}
