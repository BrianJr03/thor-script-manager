package jr.brian.thorsm.ui.top

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.code.CodeFocusStore
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.ScriptProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One script in the switcher. [running] is null while unknown. */
data class ScriptOption(val id: String, val name: String, val running: Boolean?)

data class ScriptSwitcherUiState(
    val activeId: String = "",
    /** Every profile, in registry order. */
    val options: List<ScriptOption> = emptyList(),
    /** The list of scripts is open. */
    val open: Boolean = false,
) {
    /** The switcher only shows when there is more than one script to pick. */
    val visible: Boolean get() = options.size > 1

    val active: ScriptOption? get() = options.firstOrNull { it.id == activeId }

    companion object {
        /** The state for [profiles] with [activeId] selected; [running] holds what is known of each one's state. */
        fun of(
            profiles: List<ScriptProfile>,
            activeId: String,
            running: Map<String, Boolean?>,
            open: Boolean,
        ): ScriptSwitcherUiState = ScriptSwitcherUiState(
            activeId = activeId,
            options = profiles.map { ScriptOption(it.id, it.name, running[it.id]) },
            open = open && profiles.size > 1,
        )
    }
}

sealed interface ScriptSwitcherIntent {
    data object Open : ScriptSwitcherIntent
    data object Close : ScriptSwitcherIntent
    data class Select(val profileId: String) : ScriptSwitcherIntent
}

/**
 * The script the screens show, and the rail's switcher for it. Screens key their ViewModels by [activeProfile]'s id,
 * so a switch gives them the other script's state (and coming back finds the first one's as it was left).
 */
@HiltViewModel
class ScriptSwitcherViewModel @Inject constructor(
    private val registry: ProfileRegistry,
    private val activeStore: ActiveProfileStore,
    private val repositories: ScriptRepositories,
    private val codeFocus: CodeFocusStore,
) : ViewModel() {
    private val open = MutableStateFlow(false)

    val activeProfile: StateFlow<ScriptProfile> = activeStore.active

    /**
     * Only the selected script's state is watched while the list is closed, so the other scripts' repositories don't
     * poll the root shell for a pill nobody sees.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ScriptSwitcherUiState> = combine(activeStore.active, open) { active, isOpen -> active to isOpen }
        .flatMapLatest { (active, isOpen) ->
            val watched = if (isOpen && registry.profiles.size > 1) registry.profiles else listOf(active)
            runningOf(watched).map { running -> ScriptSwitcherUiState.of(registry.profiles, active.id, running, isOpen) }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            ScriptSwitcherUiState.of(registry.profiles, activeStore.activeId, emptyMap(), open = false),
        )

    fun onIntent(intent: ScriptSwitcherIntent) {
        when (intent) {
            ScriptSwitcherIntent.Open -> open.value = registry.profiles.size > 1
            ScriptSwitcherIntent.Close -> open.value = false
            is ScriptSwitcherIntent.Select -> select(intent.profileId)
        }
    }

    private fun select(profileId: String) {
        open.value = false
        if (profileId == activeStore.activeId) return
        viewModelScope.launch {
            // The bottom screen's explanation belongs to the other script's file.
            if (activeStore.select(profileId)) codeFocus.focus(null)
        }
    }

    private fun runningOf(profiles: List<ScriptProfile>): Flow<Map<String, Boolean?>> =
        combine(profiles.map { profile -> repositories.repository(profile.id).state.map { profile.id to it.active.running } }) {
            it.toMap()
        }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
