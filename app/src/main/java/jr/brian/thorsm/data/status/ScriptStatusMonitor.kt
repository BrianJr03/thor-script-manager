package jr.brian.thorsm.data.status

import android.os.SystemClock
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.di.AppScope
import jr.brian.thorsm.domain.RunState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What is known of one script: whether it runs (null while unknown), whether it [stoppedUnexpectedly], and the version
 * it runs or would run.
 */
data class ScriptStatus(val running: Boolean?, val version: String?, val stoppedUnexpectedly: Boolean = false) {
    companion object {
        fun of(state: RunState?, version: String?): ScriptStatus =
            ScriptStatus(state?.let { it == RunState.RUNNING }, version, state == RunState.STOPPED_UNEXPECTEDLY)
    }
}

/** Every script's [ScriptStatus]: the selected script's live, the others' from a light check every 45 s. */
interface ScriptStatusSource {
    /** Every profile's status by id, while collected. */
    val statuses: Flow<Map<String, ScriptStatus>>

    /** Checks the scripts that aren't selected again now (the screen came back, the list of scripts opened). */
    fun checkNow()
}

/**
 * The [ScriptStatusSource]. The selected script's repository is polled while it's on screen anyway; the others are
 * never subscribed to (that would poll each one's root shell every few seconds). Instead one [StatusCadence], shared
 * by both screens, checks them every 45 s while anything shows them, right away after a switch, and after a command
 * of the selected script finishes (a start or stop). Each round also starts a script that stopped unexpectedly again
 * when its Settings switch is on ([RestartPolicy]).
 */
@Singleton
class ScriptStatusMonitor @Inject constructor(
    private val registry: ProfileRegistry,
    private val activeStore: ActiveProfileStore,
    private val repositories: ScriptRepositories,
    private val settings: SettingsStore,
    @param:AppScope private val scope: CoroutineScope,
) : ScriptStatusSource {
    private val nudges = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val cadence = StatusCadence(check = ::check, now = SystemClock::elapsedRealtime)
    private val restarts = RestartPolicy(now = SystemClock::elapsedRealtime)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val checked: StateFlow<Map<String, RunState?>> = activeStore.active
        .flatMapLatest { active -> cadence.watch(registry.profiles.map { it.id }, merge(nudges, commandFinished(active.id))) }
        .stateIn(scope, SharingStarted.WhileSubscribed(), emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    override val statuses: Flow<Map<String, ScriptStatus>> = activeStore.active.flatMapLatest { active ->
        combine(repositories.repository(active.id).state, checked) { snapshot, found ->
            registry.profiles.associate { profile ->
                val status = if (profile.id == active.id) {
                    ScriptStatus.of(snapshot.active.runState, snapshot.targetFolder)
                } else {
                    ScriptStatus.of(found[profile.id], repositories.repository(profile.id).state.value.targetFolder)
                }
                profile.id to status
            }
        }
    }

    override fun checkNow() {
        nudges.tryEmit(Unit)
    }

    /** Emits each time a command of [profileId] finishes. */
    private fun commandFinished(profileId: String): Flow<Unit> =
        repositories.repository(profileId).state
            .map { it.lastOutcome }
            .distinctUntilChanged()
            .drop(1)
            .filterNotNull()
            .map { }

    /** One script's part of a round: its state, and a restart when it stopped unexpectedly and that's wanted. */
    private suspend fun check(profileId: String): RunState? {
        val repository = repositories.repository(profileId)
        val shown = profileId == activeStore.activeId && repository.state.value.loaded
        // The shown script's state is polled every few seconds already.
        val state = if (shown) repository.state.value.active.runState else lightCheck(repository)
        if (state == RunState.STOPPED_UNEXPECTEDLY) restartIfWanted(profileId, repository, state)
        return state
    }

    /**
     * The first look at a script reads its folders too, for its version; after that only whether it runs. When it
     * doesn't, only its status file tells a stop from a kill, so its folders are read again if it was running or its
     * status file said so the last time they were.
     */
    private suspend fun lightCheck(repository: ScriptRepository): RunState? {
        val cached = repository.state.value
        if (!cached.loaded) {
            repository.refresh()
            return repository.state.value.active.runState
        }
        val running = repository.checkRunning() ?: return null
        if (running) return RunState.RUNNING
        if (cached.active.running == true || cached.active.statusRunning) {
            repository.refresh()
            return repository.state.value.active.runState
        }
        return RunState.STOPPED
    }

    private suspend fun restartIfWanted(profileId: String, repository: ScriptRepository, state: RunState) {
        if (!restarts.shouldRestart(profileId, state, settings.restartIfStopped(profileId))) return
        AppLog.i(TAG) { "$profileId stopped unexpectedly; starting it again" }
        scope.launch {
            // Nobody pressed anything: a version ThorSM didn't install isn't started (no question to answer).
            val outcome = repository.startAgain(interactive = false)
            AppLog.i(TAG) { "$profileId start again: ${outcome?.javaClass?.simpleName ?: "no outcome yet"}" }
            checkNow()
        }
    }

    private companion object {
        const val TAG = "ScriptStatusMonitor"
    }
}
