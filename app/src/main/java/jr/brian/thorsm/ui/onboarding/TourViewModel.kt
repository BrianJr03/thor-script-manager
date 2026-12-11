package jr.brian.thorsm.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.settings.OnboardingStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Qualifier

/**
 * The tour's state. [stepIndex] is null when it isn't running. A running tour is [visible] unless the [gate] holds it
 * back (storage gate, update dialog, trust prompt). [seen] is null until the onboarding store is read.
 */
data class TourUiState(
    val steps: List<TourStep> = tourSteps(deviceReport = false),
    val stepIndex: Int? = null,
    val gate: TourGate = TourGate(),
    val seen: Boolean? = null,
) {
    val running: Boolean get() = stepIndex != null
    val visible: Boolean get() = TourArbiter.isVisible(running, gate)
    val currentStep: TourStep? get() = stepIndex?.let(steps::getOrNull)
}

sealed interface TourIntent {
    /** Starts the tour from its first step (Replay tour); does nothing while it runs. */
    data object Start : TourIntent
    data object Next : TourIntent

    /** The step before; on the first step it leaves the tour, like Skip. */
    data object Back : TourIntent
    data object Skip : TourIntent

    /** Done on the last step. */
    data object Finish : TourIntent

    /**
     * The active script changed: [deviceReport] when it asks for device reports, which adds the device report step.
     * A running tour keeps its steps; the next one picks this up.
     */
    data class ScriptChanged(val deviceReport: Boolean) : TourIntent

    /** What else is on screen changed (storage gate, update dialog, trust prompt). */
    data class GateChanged(val gate: TourGate) : TourIntent
}

/** Whether the tour starts on its own; [TOUR_AUTO_START] in the app, set by the tests. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TourAutoStart

@Module
@InstallIn(SingletonComponent::class)
object TourModule {
    @Provides
    @TourAutoStart
    fun provideTourAutoStart(): Boolean = TOUR_AUTO_START
}

/**
 * Runs the onboarding tour (top screen only). It starts on its own once, when [autoStart] is on and the tour wasn't
 * seen, as soon as the storage gate is passed; [TourIntent.Start] replays it any time. Finishing, skipping or backing
 * out of the first step marks it seen in [OnboardingStore] (app-wide, not per script, left out of backups).
 */
@HiltViewModel
class TourViewModel @Inject constructor(
    private val store: OnboardingStore,
    @param:TourAutoStart private val autoStart: Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(TourUiState())
    val state: StateFlow<TourUiState> = _state.asStateFlow()

    /** Set once the tour started on its own, so it never does twice in one run (a skip still being saved). */
    private var autoStarted = false

    /** The active script asks for device reports (see [TourIntent.ScriptChanged]). */
    private var deviceReport = false

    init {
        viewModelScope.launch {
            store.tourSeen.collect { seen ->
                _state.update { it.copy(seen = seen) }
                maybeAutoStart()
            }
        }
    }

    fun onIntent(intent: TourIntent) {
        when (intent) {
            TourIntent.Start -> start()
            TourIntent.Next -> next()
            TourIntent.Back -> back()
            TourIntent.Skip, TourIntent.Finish -> end()
            is TourIntent.ScriptChanged -> {
                deviceReport = intent.deviceReport
                if (!_state.value.running) _state.update { it.copy(steps = tourSteps(deviceReport)) }
            }
            is TourIntent.GateChanged -> {
                _state.update { it.copy(gate = intent.gate) }
                maybeAutoStart()
            }
        }
    }

    private fun maybeAutoStart() {
        val s = _state.value
        if (TourArbiter.shouldAutoStart(autoStart, s.seen, s.running, autoStarted, s.gate)) {
            autoStarted = true
            AppLog.i(TAG) { "starting the tour on its own" }
            start()
        }
    }

    private fun start() {
        if (_state.value.running) return
        val steps = tourSteps(deviceReport)
        if (steps.isEmpty()) return
        _state.update { it.copy(steps = steps, stepIndex = 0) }
    }

    private fun next() {
        val s = _state.value
        val step = s.stepIndex ?: return
        val next = tourNextStep(step, s.steps.size)
        if (next == null) end() else _state.update { it.copy(stepIndex = next) }
    }

    private fun back() {
        val step = _state.value.stepIndex ?: return
        val back = tourBackStep(step)
        if (back == null) end() else _state.update { it.copy(stepIndex = back) }
    }

    /** Finished or skipped: either way it doesn't start on its own again. */
    private fun end() {
        if (!_state.value.running) return
        _state.update { it.copy(stepIndex = null) }
        viewModelScope.launch {
            runCatching { store.setTourSeen() }.onFailure { AppLog.w(TAG, it) { "cannot save the tour as seen" } }
        }
    }

    private companion object {
        const val TAG = "Tour"
    }
}
