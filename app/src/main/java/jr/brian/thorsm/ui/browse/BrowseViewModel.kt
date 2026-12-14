package jr.brian.thorsm.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.ReleasesState
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.code.CodeFocusStore
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.domain.NotRunningYet
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BrowseUiState(
    /** Every script ThorSM supports, in registry order. */
    val cards: List<BrowseCard> = emptyList(),
    val nav: BrowseNav = BrowseNav(),
)

sealed interface BrowseIntent {
    /** Reads every script's folders and state once, and fetches the releases not fetched yet (the list opened). */
    data object Load : BrowseIntent

    /** Reads [profileId]'s script again (every script when null), releases included. */
    data class Refresh(val profileId: String? = null) : BrowseIntent

    /** Shows [profileId]'s page without making it active; [focusPage] moves focus onto it. */
    data class Open(val profileId: String, val focusPage: Boolean = true) : BrowseIntent

    /** Back to the list; [focusCard] puts focus straight back on the page's card. */
    data class Close(val focusCard: Boolean) : BrowseIntent

    data object FocusHandled : BrowseIntent
    data class MakeActive(val profileId: String) : BrowseIntent

    /** [profileId]'s script stopped unexpectedly: run the same start as last time. */
    data class StartAgain(val profileId: String) : BrowseIntent

    /** Start on the list's notice: opens [profileId]'s page, which runs [notice]'s start the way it runs any start. */
    data class StartNotRunningYet(val profileId: String, val notice: NotRunningYet) : BrowseIntent

    /** The page has run the start [StartNotRunningYet] asked for. */
    data object StartHandled : BrowseIntent

    /** Hide on the list's notice: [profileId]'s notice stays hidden for [tag] until a newer version is installed. */
    data class HideNotRunningYet(val profileId: String, val tag: String) : BrowseIntent
}

/**
 * Browse: every script ThorSM supports, separate from the active one, and the page of the one opened. One per
 * activity, so the top screen can open a page from a notification or from Active.
 *
 * Each script's folders and running state are read once when the list opens and on Refresh, never watched: watching a
 * script's state polls the root shell every few seconds, for every script. Releases come from each script's releases
 * repository, fetched once and kept in memory.
 */
@HiltViewModel
class BrowseViewModel @Inject constructor(
    private val registry: ProfileRegistry,
    activeStore: ActiveProfileStore,
    private val repositories: ScriptRepositories,
    codeFocus: CodeFocusStore,
    private val settings: SettingsStore,
) : ViewModel() {
    private val navigator = BrowseNavigator { id ->
        // The bottom screen's line explanation belongs to the other script's file.
        activeStore.select(id).also { selected -> if (selected) codeFocus.focus(null) }
    }
    private val cardOrder = BrowseCards.order(registry)
    private val snapshots = MutableStateFlow(registry.profiles.associate { it.id to repositories.repository(it.id).state.value })
    private val reads = mutableMapOf<String, Job>()
    private val starts = mutableMapOf<String, Job>()

    private val releases: Flow<Map<String, ReleasesState>> =
        combine(registry.profiles.map { profile -> repositories.get(profile.id).releases.state.map { profile.id to it } }) {
            it.toMap()
        }

    private val hiddenTags: Flow<Map<String, String?>> =
        combine(registry.profiles.map { profile -> settings.hiddenNotRunningTag(profile.id).map { profile.id to it } }) {
            it.toMap()
        }

    /**
     * Shared eagerly: nothing upstream polls (the snapshots are this view model's own reads), and the page asked for
     * from outside must be there on the first frame Browse shows. The first value has no "isn't running yet" notices,
     * since which ones the user hid is only known once the settings are read.
     */
    val state: StateFlow<BrowseUiState> = combine(
        activeStore.active,
        snapshots,
        releases,
        hiddenTags,
        navigator.state,
    ) { active, s, r, hidden, nav ->
        BrowseUiState(BrowseCards.of(cardOrder, active.id, s, r, hidden), nav)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        BrowseUiState(
            BrowseCards.of(cardOrder, activeStore.activeId, snapshots.value, releasesNow()).map { it.copy(notRunningYet = null) },
            navigator.state.value,
        ),
    )

    fun onIntent(intent: BrowseIntent) {
        when (intent) {
            BrowseIntent.Load -> read(force = false, profileId = null)
            is BrowseIntent.Refresh -> read(force = true, profileId = intent.profileId)
            is BrowseIntent.Open -> navigator.open(intent.profileId, intent.focusPage)
            is BrowseIntent.Close -> navigator.close(intent.focusCard)
            BrowseIntent.FocusHandled -> navigator.focusHandled()
            is BrowseIntent.MakeActive -> viewModelScope.launch { navigator.makeActive(intent.profileId) }
            is BrowseIntent.StartAgain -> startAgain(intent.profileId)
            is BrowseIntent.StartNotRunningYet -> navigator.open(intent.profileId, focusPage = true, start = intent.notice)
            BrowseIntent.StartHandled -> navigator.startHandled()
            is BrowseIntent.HideNotRunningYet -> viewModelScope.launch { settings.hideNotRunning(intent.profileId, intent.tag) }
        }
    }

    private fun releasesNow(): Map<String, ReleasesState> =
        registry.profiles.associate { it.id to repositories.get(it.id).releases.state.value }

    /** Starts [profileId] again, once at a time, then shows its state after the start. */
    private fun startAgain(profileId: String) {
        if (starts[profileId]?.isActive == true) return
        val scripts = repositories.repository(profileId)
        starts[profileId] = viewModelScope.launch {
            scripts.startAgain()
            snapshots.update { it + (profileId to scripts.state.value) }
        }
    }

    /** One read of each script's folders and state, and its releases ([force] fetches them again). */
    private fun read(force: Boolean, profileId: String?) {
        registry.profiles.filter { profileId == null || it.id == profileId }.forEach { profile ->
            val services = repositories.get(profile.id)
            viewModelScope.launch { services.releases.load(force) }
            if (reads[profile.id]?.isActive == true) return@forEach
            reads[profile.id] = viewModelScope.launch {
                services.scripts.refresh()
                snapshots.update { it + (profile.id to services.scripts.state.value) }
            }
        }
    }
}
