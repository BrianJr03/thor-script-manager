package jr.brian.thorsm.data.status

import android.os.SystemClock
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.di.AppScope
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** What is known of one script: whether it runs (null while unknown) and the version it runs or would run. */
data class ScriptStatus(val running: Boolean?, val version: String?)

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
 * of the selected script finishes (a start or stop).
 */
@Singleton
class ScriptStatusMonitor @Inject constructor(
    private val registry: ProfileRegistry,
    private val activeStore: ActiveProfileStore,
    private val repositories: ScriptRepositories,
    @param:AppScope scope: CoroutineScope,
) : ScriptStatusSource {
    private val nudges = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val cadence = StatusCadence(check = ::check, now = SystemClock::elapsedRealtime)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val others: StateFlow<Map<String, Boolean?>> = activeStore.active
        .flatMapLatest { active ->
            val ids = registry.profiles.map { it.id } - active.id
            if (ids.isEmpty()) flowOf(emptyMap()) else cadence.watch(ids, merge(nudges, commandFinished(active.id)))
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(), emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    override val statuses: Flow<Map<String, ScriptStatus>> = activeStore.active.flatMapLatest { active ->
        combine(repositories.repository(active.id).state, others) { snapshot, checked ->
            registry.profiles.associate { profile ->
                val status = if (profile.id == active.id) {
                    ScriptStatus(snapshot.active.running, snapshot.targetFolder)
                } else {
                    ScriptStatus(checked[profile.id], repositories.repository(profile.id).state.value.targetFolder)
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

    /** The first look at a script reads its folders too, for its version; after that only whether it runs. */
    private suspend fun check(profileId: String): Boolean? {
        val repository = repositories.repository(profileId)
        if (!repository.state.value.loaded) {
            repository.refresh()
            return repository.state.value.active.running
        }
        return repository.checkRunning()
    }
}
