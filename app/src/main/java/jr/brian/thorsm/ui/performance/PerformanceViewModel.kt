package jr.brian.thorsm.ui.performance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.log.DropcacheLogParser
import jr.brian.thorsm.data.log.ScriptSession
import jr.brian.thorsm.data.meminfo.MemInfo
import jr.brian.thorsm.data.meminfo.MemoryMonitor
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PerformanceLocal(
    val loading: Boolean = true,
    val sessions: List<ScriptSession> = emptyList(),
    val selected: Int = -1,
    /** true: the full log through root. false: the last lines of the status file. */
    val fromRoot: Boolean = false,
    val error: String? = null,
)

data class PerformanceUiState(
    val local: PerformanceLocal = PerformanceLocal(),
    val memory: List<MemInfo> = emptyList(),
    val activeFolder: String? = null,
) {
    val session: ScriptSession? get() = local.sessions.getOrNull(local.selected)

    /** Only the last session can still be running; earlier ones without a stop line ended with a restart or reboot. */
    val sessionIsLatest: Boolean get() = local.selected == local.sessions.lastIndex
}

sealed interface PerformanceIntent {
    data object Reload : PerformanceIntent
    data class Select(val index: Int) : PerformanceIntent
}

@HiltViewModel
class PerformanceViewModel @Inject constructor(
    repositories: ScriptRepositories,
    private val memoryMonitor: MemoryMonitor,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    // The selected script's; following a switch to another one comes with the script switcher.
    private val repository = repositories.active.scripts
    private val local = MutableStateFlow(PerformanceLocal())

    val state: StateFlow<PerformanceUiState> = combine(local, memoryMonitor.memory, repository.state) { l, m, s ->
        PerformanceUiState(l, m, s.active.activeFolder ?: s.active.lastRanFolder)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        // Start from what is already known, so the first frame isn't an empty section.
        repository.state.value.let { s -> PerformanceUiState(local.value, memoryMonitor.memory.value, s.active.activeFolder ?: s.active.lastRanFolder) },
    )

    fun onIntent(intent: PerformanceIntent) {
        when (intent) {
            PerformanceIntent.Reload -> reload()
            is PerformanceIntent.Select -> local.update { it.copy(selected = intent.index) }
        }
    }

    private fun reload() {
        viewModelScope.launch {
            local.update { it.copy(loading = true, error = null) }
            repository.readLog()
                .onSuccess { log ->
                    val sessions = withContext(io) { visibleSessions(DropcacheLogParser().parse(log.text).sessions) }
                    local.update {
                        val keep = it.selected.takeIf { i -> i in sessions.indices && sessions.size == it.sessions.size }
                        val withData = sessions.indexOfLast { s -> s.samples.isNotEmpty() }
                        PerformanceLocal(false, sessions, keep ?: withData.takeIf { i -> i >= 0 } ?: sessions.lastIndex, log.fromRoot, null)
                    }
                }
                .onFailure { e -> local.update { it.copy(loading = false, error = e.message) } }
        }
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
