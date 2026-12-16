package jr.brian.thorsm.ui.performance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.log.DropcacheLogParser
import jr.brian.thorsm.data.log.SaveScriptLogParser
import jr.brian.thorsm.data.log.ScriptSession
import jr.brian.thorsm.data.log.TimelineEvent
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.data.meminfo.MemoryMonitor
import jr.brian.thorsm.data.profile.LogFormat
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.snapshots.BackupStorage
import jr.brian.thorsm.di.IoDispatcher
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.named
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PerformanceLocal(
    val loading: Boolean = true,
    val sessions: List<ScriptSession> = emptyList(),
    val selected: Int = -1,
    /** true: the full log through root. false: the last lines of the status file. */
    val fromRoot: Boolean = false,
    val error: String? = null,
    /** An event log's events (SaveScript's), oldest first; empty for a log of sessions. */
    val events: List<TimelineEvent> = emptyList(),
    /** What the timeline calls each emulator id and app package in [events]; others show their id. */
    val names: Map<String, UiText> = emptyMap(),
)

/** The backup storage card: SaveScript's snapshots per emulator and app backups per app, from its snapshot list. */
data class StorageCard(
    val loading: Boolean = true,
    /** A list was read (made now, or the last one); before that there is nothing to sum. */
    val listed: Boolean = false,
    val storage: BackupStorage = BackupStorage(),
    /** Emulators by id, named after the apps installed here; an emulator not in the watch list shows its id. */
    val emulators: Map<String, WatchedEmulator> = emptyMap(),
    /** App names by package, for the backed-up apps installed here; an app without one shows its package. */
    val appNames: Map<String, String> = emptyMap(),
    /** Why the list couldn't be made now (the last one may still show), or why there is none. */
    val error: UiText? = null,
    /** Every snapshot and app backup in the list, for the timeline's snapshot size chart. */
    val kept: Set<BackupKey> = emptySet(),
) {
    /** The backups still kept, or null before a list was read. */
    val keptOrNull: Set<BackupKey>? get() = kept.takeIf { listed }
}

data class PerformanceUiState(
    val local: PerformanceLocal = PerformanceLocal(),
    val memory: List<MemInfo> = emptyList(),
    val activeFolder: String? = null,
    /** The script is tuned to the device's RAM, so live memory belongs here. */
    val showLiveMemory: Boolean = true,
    /** The script writes a log of sessions and memory readings ThorSM can read, so its sessions and charts belong here. */
    val showSessions: Boolean = true,
    /** The script writes a log of events (backups, restores) ThorSM can read, so its timeline belongs here. */
    val showTimeline: Boolean = false,
    /** The script's status file, whose last lines stand in for the log without root. */
    val statusFile: String = "",
    /** The script's live CPU and memory; null when ThorSM can't tell its process. */
    val usage: ScriptUsage? = null,
    /** The script's name, for the use card's title. */
    val scriptName: String = "",
    /** The script takes backups, which show as spikes in its use. */
    val backups: Boolean = false,
    /** The space the script's backups take; null when it has no snapshots. */
    val storage: StorageCard? = null,
) {
    val session: ScriptSession? get() = local.sessions.getOrNull(local.selected)

    /** Only the last session can still be running; earlier ones without a stop line ended with a restart or reboot. */
    val sessionIsLatest: Boolean get() = local.selected == local.sessions.lastIndex

    /** A log section shows, with its Reload button. */
    val showLog: Boolean get() = showSessions || showTimeline

    /** The log read so far has something to show. */
    val hasLog: Boolean get() = local.sessions.isNotEmpty() || local.events.isNotEmpty()
}

sealed interface PerformanceIntent {
    data object Reload : PerformanceIntent
    data class Select(val index: Int) : PerformanceIntent
}

@HiltViewModel(assistedFactory = PerformanceViewModel.Factory::class)
class PerformanceViewModel @AssistedInject constructor(
    @Assisted profileId: String,
    repositories: ScriptRepositories,
    private val memoryMonitor: MemoryMonitor,
    private val labels: AppLabels,
    usageMonitors: ScriptUsageMonitors,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val services = repositories.get(profileId)
    private val repository = services.scripts
    private val capabilities = repository.profile.capabilities
    private val logFormat = repository.profile.runtime.logFormat.takeIf { capabilities.performanceLog }
    private val local = MutableStateFlow(PerformanceLocal())

    /** The script's use, shared with the bottom screen; read only while something collects it. */
    private val usage: StateFlow<ScriptUsage?> = usageMonitors.get(profileId)?.usage ?: MutableStateFlow(null)

    private val storage = MutableStateFlow(services.snapshots?.let { StorageCard() })

    val state: StateFlow<PerformanceUiState> = combine(local, memoryMonitor.memory, repository.state, usage, storage) { l, m, s, u, st ->
        uiState(l, m, s, u, st)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        // Start from what is already known, so the first frame isn't an empty section.
        uiState(local.value, memoryMonitor.memory.value, repository.state.value, usage.value, storage.value),
    )

    private fun uiState(
        local: PerformanceLocal,
        memory: List<MemInfo>,
        script: ScriptSnapshot,
        usage: ScriptUsage?,
        storage: StorageCard?,
    ) = PerformanceUiState(
        local = local,
        memory = memory,
        activeFolder = script.active.activeFolder ?: script.active.lastRanFolder,
        showLiveMemory = capabilities.liveMemory,
        showSessions = logFormat == LogFormat.DROPCACHE,
        showTimeline = logFormat == LogFormat.SAVESCRIPT,
        statusFile = repository.profile.status.file,
        usage = usage,
        scriptName = repository.profile.name,
        backups = capabilities.snapshots,
        storage = storage,
    )

    fun onIntent(intent: PerformanceIntent) {
        when (intent) {
            PerformanceIntent.Reload -> reload()
            is PerformanceIntent.Select -> local.update { it.copy(selected = intent.index) }
        }
    }

    private fun reload() {
        reloadStorage()
        // Only a log ThorSM can read becomes sessions or a timeline; other scripts show only their live use.
        val format = logFormat
        if (format == null) {
            local.update { it.copy(loading = false) }
            return
        }
        viewModelScope.launch {
            local.update { it.copy(loading = true, error = null) }
            val read = repository.readLog()
            when (format) {
                LogFormat.DROPCACHE -> read.onSuccess { log ->
                    val sessions = withContext(io) { visibleSessions(DropcacheLogParser().parse(log.text).sessions) }
                    local.update {
                        val keep = it.selected.takeIf { i -> i in sessions.indices && sessions.size == it.sessions.size }
                        val withData = sessions.indexOfLast { s -> s.samples.isNotEmpty() }
                        PerformanceLocal(false, sessions, keep ?: withData.takeIf { i -> i >= 0 } ?: sessions.lastIndex, log.fromRoot, null)
                    }
                }
                LogFormat.SAVESCRIPT -> read.onSuccess { log ->
                    val events = withContext(io) { SaveScriptLogParser().parse(log.text).events }
                    // The last names stay until these resolve, so a reload doesn't flash raw ids.
                    local.update { PerformanceLocal(loading = false, events = events, fromRoot = log.fromRoot, names = it.names) }
                    val names = resolveNames(events)
                    local.update { it.copy(names = names) }
                }
            }
            read.onFailure { e -> local.update { it.copy(loading = false, error = e.message) } }
        }
    }

    /**
     * Makes the snapshot list again (one quiet root call: no banner, no trust question) and sums it per emulator. When
     * the list can't be made, the last one is summed, with the reason.
     */
    private fun reloadStorage() {
        val snapshots = services.snapshots ?: return
        viewModelScope.launch {
            storage.update { it?.copy(loading = true) }
            // The version folder is known once the script's state has loaded.
            val folder = repository.state.first { it.loaded }.targetFolder
            if (folder == null) {
                storage.value = StorageCard(loading = false, error = UiText.Res(R.string.backup_storage_no_version, listOf(repository.profile.name)))
                return@launch
            }
            val read = snapshots.refresh(folder, quiet = true)
            val appBackups = read.data.appBackups
            storage.value = StorageCard(
                loading = false,
                listed = read.data.listed,
                storage = withContext(io) { BackupStorage.of(read.data.snapshots, appBackups) },
                emulators = emulators(folder),
                appNames = labels.names(appBackups.mapTo(mutableSetOf()) { it.packageName }),
                kept = read.data.snapshots.mapTo(mutableSetOf()) { BackupKey(it.emulator, it.id) } +
                    appBackups.map { BackupKey(it.packageName, it.id) },
                error = read.error,
            )
        }
    }

    /** The names of the emulators (from the watch list) and apps installed here that [events] name. */
    private suspend fun resolveNames(events: List<TimelineEvent>): Map<String, UiText> {
        val ids = timelineIds(events)
        val emulators = repository.state.first { it.loaded }.targetFolder?.let { emulators(it) }.orEmpty()
        return timelineNames(ids, emulators, labels.names(ids - emulators.keys))
    }

    /** [folder]'s watch list by id, named after the apps installed here. */
    private suspend fun emulators(folder: String): Map<String, WatchedEmulator> {
        val items = services.folders.watchList(folder)?.items.orEmpty()
        val names = labels.installed(items.map { it.packageName }.distinct()).associate { it.packageName to it.label }
        return items.named(names).associateBy { it.id }
    }

    @AssistedFactory
    interface Factory {
        fun create(profileId: String): PerformanceViewModel
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L

        /**
         * Sessions worth a chip: ones with readings or drops, plus the latest. A run of quick restarts or reboots leaves
         * many sessions with only a start line (27 sessions, 15 empty, in a real Thor log).
         */
        fun visibleSessions(all: List<ScriptSession>): List<ScriptSession> =
            all.filterIndexed { i, s -> i == all.lastIndex || s.samples.isNotEmpty() || s.drops.isNotEmpty() }
    }
}
