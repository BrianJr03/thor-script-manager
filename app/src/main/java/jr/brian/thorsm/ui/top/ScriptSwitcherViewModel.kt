package jr.brian.thorsm.ui.top

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.code.CodeFocusStore
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.status.ScriptStatus
import jr.brian.thorsm.data.status.ScriptStatusSource
import jr.brian.thorsm.ui.tools.GamesWarningSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * One script in the switcher. [running] is null while unknown; [version] is the one it runs or would run;
 * [stoppedUnexpectedly]: its process went away without a stop; [gamesToChoose]: its games need the user (SaveScript:
 * games to choose, or new games left out).
 */
data class ScriptOption(
    val id: String,
    val name: String,
    val running: Boolean?,
    val version: String? = null,
    val stoppedUnexpectedly: Boolean = false,
    val gamesToChoose: Boolean = false,
)

data class ScriptSwitcherUiState(
    val activeId: String = "",
    /** Every profile, in registry order. */
    val options: List<ScriptOption> = emptyList(),
    /** The list of scripts is open: the top screen's dialog, or the bottom screen's expanded list. */
    val open: Boolean = false,
) {
    /** The switcher only shows (and the list only opens) when there is more than one script to pick. */
    val visible: Boolean get() = options.size > 1

    val active: ScriptOption? get() = options.firstOrNull { it.id == activeId }

    /** How many of the scripts not shown are known to run. */
    val othersRunning: Int get() = options.count { it.id != activeId && it.running == true }

    companion object {
        /**
         * The state for [profiles] with [activeId] selected; [statuses] holds what is known of each one, and
         * [gamesToChoose] the ids of those whose games need the user.
         */
        fun of(
            profiles: List<ScriptProfile>,
            activeId: String,
            statuses: Map<String, ScriptStatus>,
            open: Boolean,
            gamesToChoose: Set<String> = emptySet(),
        ): ScriptSwitcherUiState = ScriptSwitcherUiState(
            activeId = activeId,
            options = profiles.map { profile ->
                val status = statuses[profile.id]
                ScriptOption(
                    profile.id, profile.name, status?.running, status?.version, status?.stoppedUnexpectedly == true,
                    gamesToChoose = profile.id in gamesToChoose,
                )
            },
            open = open && profiles.size > 1,
        )
    }
}

sealed interface ScriptSwitcherIntent {
    data object Open : ScriptSwitcherIntent
    data object Close : ScriptSwitcherIntent
    data object Toggle : ScriptSwitcherIntent
    data class Select(val profileId: String) : ScriptSwitcherIntent

    /** Shows the next script in registry order (R2), wrapping around. Never starts or stops one. */
    data object Next : ScriptSwitcherIntent

    /** Shows the previous script in registry order (L2), wrapping around. */
    data object Previous : ScriptSwitcherIntent

    /** Check the scripts not shown again now: the screen came back. */
    data object CheckNow : ScriptSwitcherIntent
}

/**
 * The script the screens show, and the switcher for it (the rail's pill and dialog, the bottom screen's list). Screens
 * key their ViewModels by [activeProfile]'s id, so a switch gives them the other script's state (and coming back finds
 * the first one's as it was left). Whether each script runs comes from [ScriptStatusSource]: the shown one live, the
 * others from a light check every 45 s, so their repositories don't poll the root shell for a list nobody reads.
 */
@HiltViewModel
class ScriptSwitcherViewModel @Inject constructor(
    private val registry: ProfileRegistry,
    private val activeStore: ActiveProfileStore,
    private val statuses: ScriptStatusSource,
    private val codeFocus: CodeFocusStore,
    gamesWarnings: GamesWarningSource,
) : ViewModel() {
    private val open = MutableStateFlow(false)

    val activeProfile: StateFlow<ScriptProfile> = activeStore.active

    val state: StateFlow<ScriptSwitcherUiState> =
        combine(activeStore.active, statuses.statuses, open, gamesWarnings.profiles) { active, known, isOpen, games ->
            ScriptSwitcherUiState.of(registry.profiles, active.id, known, isOpen, games)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            ScriptSwitcherUiState.of(registry.profiles, activeStore.activeId, emptyMap(), open = false),
        )

    fun onIntent(intent: ScriptSwitcherIntent) {
        when (intent) {
            ScriptSwitcherIntent.Open -> open()
            ScriptSwitcherIntent.Close -> open.value = false
            ScriptSwitcherIntent.Toggle -> if (open.value) open.value = false else open()
            is ScriptSwitcherIntent.Select -> select(intent.profileId)
            ScriptSwitcherIntent.Next -> step(1)
            ScriptSwitcherIntent.Previous -> step(-1)
            ScriptSwitcherIntent.CheckNow -> statuses.checkNow()
        }
    }

    private fun open() {
        if (registry.profiles.size < 2) return
        open.value = true
        statuses.checkNow()
    }

    /** Selects the script [by] places from the shown one, wrapping around; nothing with one script or the list open. */
    private fun step(by: Int) {
        if (open.value) return
        val ids = registry.profiles.map { it.id }
        val target = stepProfile(ids, activeStore.activeId, by) ?: return
        select(target)
    }

    private fun select(profileId: String) {
        open.value = false
        if (profileId == activeStore.activeId) return
        viewModelScope.launch {
            // The bottom screen's explanation belongs to the other script's file.
            if (activeStore.select(profileId)) codeFocus.focus(null)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * The id [by] places from [activeId] in [ids], wrapping around; null when there is nothing else to show (one script or
 * none). An [activeId] not in [ids] steps from the first.
 */
internal fun stepProfile(ids: List<String>, activeId: String, by: Int): String? {
    if (ids.size < 2) return null
    val from = ids.indexOf(activeId).coerceAtLeast(0)
    return ids[(from + by).mod(ids.size)]
}
