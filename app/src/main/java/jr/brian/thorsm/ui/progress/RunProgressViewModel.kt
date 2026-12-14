package jr.brian.thorsm.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ProfileServices
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.apps.PackageNames
import jr.brian.thorsm.data.progress.ProgressRun
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

sealed interface RunProgressIntent {
    /** The app came back on screen: pick up a run that started meanwhile, or before ThorSM opened. */
    data object Check : RunProgressIntent
}

/**
 * The bottom screen's progress card for one script ([card]): the long run while it goes, ticking each second, and for
 * [RunCard.lingerMs] after it ended. It looks for a run that goes on when the version changes and when the app comes
 * back; it reads nothing while no run is followed.
 */
@HiltViewModel(assistedFactory = RunProgressViewModel.Factory::class)
class RunProgressViewModel @AssistedInject constructor(
    @Assisted profileId: String,
    repositories: ScriptRepositories,
    private val labels: AppLabels,
) : ViewModel() {
    private val services: ProfileServices = repositories.get(profileId)
    private val progress = services.progress
    private val names = mutableMapOf<String, String?>()

    @OptIn(ExperimentalCoroutinesApi::class)
    val card: StateFlow<RunCardUiState?> = (progress?.run ?: flowOf(null))
        .transformLatest { run ->
            val label = run?.let { labelOf(it) }
            val appNames = run?.let { appNamesOf(it) }.orEmpty()
            while (true) {
                val card = RunCard.of(run, label, System.currentTimeMillis(), appNames)
                emit(card)
                if (card == null || run == null) return@transformLatest
                delay(if (run.running) TICK_MS else (run.endedAtMs ?: 0L) + RunCard.lingerMs(run) - System.currentTimeMillis())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    init {
        viewModelScope.launch {
            services.scripts.state.map { it.targetFolder }.distinctUntilChanged().collect { folder -> folder?.let { progress?.resume(it) } }
        }
    }

    fun onIntent(intent: RunProgressIntent) {
        when (intent) {
            RunProgressIntent.Check -> viewModelScope.launch { services.scripts.state.value.targetFolder?.let { progress?.resume(it) } }
        }
    }

    /** The name of what [run] runs on: the app's label, or the emulator's app's label; null when there's none. */
    private suspend fun labelOf(run: ProgressRun): String? {
        val subject = run.shownSubject ?: return null
        val key = "${run.folder}/$subject"
        if (key in names) return names[key]
        val pkg = if (run.command.appSubject) {
            subject
        } else {
            services.folders.watchList(run.folder)?.items?.firstOrNull { it.id == subject }?.packageName
        }
        val label = pkg?.let { labels.names(listOf(it))[it] }
        names[key] = label
        return label
    }

    /** App names for the packages SaveScript's reason mentions, once the run ended with one. */
    private suspend fun appNamesOf(run: ProgressRun): Map<String, String> {
        val reason = (run.end?.failure as? UiText.Raw)?.text ?: return emptyMap()
        val packages = PackageNames.findIn(reason)
        return if (packages.isEmpty()) emptyMap() else labels.names(packages)
    }

    @AssistedFactory
    interface Factory {
        fun create(profileId: String): RunProgressViewModel
    }

    private companion object {
        const val TICK_MS = 1_000L
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
