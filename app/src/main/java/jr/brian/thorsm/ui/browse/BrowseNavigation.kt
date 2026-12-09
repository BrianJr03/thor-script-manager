package jr.brian.thorsm.ui.browse

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Which script's page Browse shows, and where focus goes when a page opens or closes. */
data class BrowseNav(
    /** The script whose page is open; null shows the list. */
    val browsedId: String? = null,
    /** Move focus onto the page once it shows: it was opened from the content, not from a notification. */
    val focusPage: Boolean = false,
    /** The card to put focus back on once the list shows again: the script whose page just closed. */
    val returnTo: String? = null,
    /** Focus [returnTo] right away (focus was in the content); otherwise D-pad Right from the rail lands on it. */
    val focusCard: Boolean = false,
    /** The script just made active from its page, for a short confirmation there. */
    val madeActive: String? = null,
)

/**
 * Browse's list and pages. Opening and closing a page never changes the active script; only [makeActive] does,
 * through [select] (which picks the script the other sections and the control panel show).
 */
class BrowseNavigator(private val select: suspend (String) -> Boolean) {
    private val _state = MutableStateFlow(BrowseNav())
    val state: StateFlow<BrowseNav> = _state.asStateFlow()

    /** Shows [profileId]'s page; [focusPage] when the user opened it from the content. */
    fun open(profileId: String, focusPage: Boolean) {
        _state.value = BrowseNav(browsedId = profileId, focusPage = focusPage)
    }

    /** Back to the list, with [focusCard] saying whether focus goes straight back to the page's card. */
    fun close(focusCard: Boolean) {
        _state.update { BrowseNav(returnTo = it.browsedId, focusCard = focusCard) }
    }

    /** The screen has moved focus as [BrowseNav.focusPage] or [BrowseNav.returnTo] asked. */
    fun focusHandled() {
        _state.update { it.copy(focusPage = false, returnTo = null, focusCard = false) }
    }

    /** Makes [profileId] the active script. False, changing nothing, when it can't be selected. */
    suspend fun makeActive(profileId: String): Boolean {
        if (!select(profileId)) return false
        _state.update { if (it.browsedId == profileId) it.copy(madeActive = profileId) else it }
        return true
    }
}
