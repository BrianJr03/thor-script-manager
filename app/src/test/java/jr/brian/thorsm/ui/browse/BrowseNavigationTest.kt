package jr.brian.thorsm.ui.browse

import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.settings.TestDataStores
import jr.brian.thorsm.domain.NotRunningYet
import jr.brian.thorsm.ui.top.SectionRequest
import jr.brian.thorsm.ui.top.TopSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Browse's list and pages never change the active script; Make active does. Checked against the real store. */
class BrowseNavigationTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val ayn = AynRamScriptProfile
    private val save = SaveScriptProfile
    private val registry = ProfileRegistry(ProfileRegistry.BUILT_IN)

    /** [block] gets the store, a navigator that selects through it, and every id it was asked to select. */
    private fun withNavigator(block: suspend (ActiveProfileStore, BrowseNavigator, List<String>) -> Unit) {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            val active = ActiveProfileStore(store, registry, scope)
            // Start on AynRamScript, not the default, so browsing SaveScript would show a switch.
            active.select(ayn.id)
            withTimeout(TIMEOUT_MS) { active.active.first { it.id == ayn.id } }
            val selected = mutableListOf<String>()
            val navigator = BrowseNavigator { id ->
                selected += id
                active.select(id)
            }
            block(active, navigator, selected)
        }
    }

    @Test
    fun `list to page and back keeps the browsed id and never switches`() = withNavigator { active, navigator, selected ->
        navigator.open(save.id, focusPage = true)
        assertEquals(save.id, navigator.state.value.browsedId)
        assertTrue(navigator.state.value.focusPage)
        navigator.focusHandled()
        assertFalse(navigator.state.value.focusPage)
        assertEquals(save.id, navigator.state.value.browsedId)

        navigator.close(focusCard = true)
        assertNull(navigator.state.value.browsedId)
        // The list puts focus back on the card of the page just closed.
        assertEquals(save.id, navigator.state.value.returnTo)
        assertTrue(navigator.state.value.focusCard)
        navigator.focusHandled()
        assertNull(navigator.state.value.returnTo)

        assertTrue(selected.isEmpty())
        assertEquals(ayn.id, active.active.value.id)
    }

    @Test
    fun `Start on the list's notice opens the page, which runs it once, without switching`() = withNavigator { active, navigator, selected ->
        val notice = NotRunningYet("v0.1.2", "v0.1.2", "v0.1.1", activeRuns = true, SaveScriptCommands.START)
        navigator.open(save.id, focusPage = true, start = notice)
        assertEquals(save.id, navigator.state.value.browsedId)
        assertEquals(notice, navigator.state.value.start)
        // Moving focus onto the page leaves the start for the page to run.
        navigator.focusHandled()
        assertEquals(notice, navigator.state.value.start)
        navigator.startHandled()
        assertNull(navigator.state.value.start)
        assertEquals(save.id, navigator.state.value.browsedId)
        assertTrue(selected.isEmpty())
        assertEquals(ayn.id, active.active.value.id)
        // Opening a page any other way never starts anything.
        navigator.close(focusCard = true)
        navigator.open(save.id, focusPage = true)
        assertNull(navigator.state.value.start)
    }

    @Test
    fun `B on the rail closes the page without pulling focus off the rail`() = withNavigator { _, navigator, _ ->
        navigator.open(save.id, focusPage = true)
        navigator.close(focusCard = false)
        assertEquals(save.id, navigator.state.value.returnTo)
        assertFalse(navigator.state.value.focusCard)
    }

    @Test
    fun `Make active selects the profile and confirms on its page`() = withNavigator { active, navigator, selected ->
        navigator.open(save.id, focusPage = true)
        assertTrue(navigator.makeActive(save.id))
        assertEquals(listOf(save.id), selected)
        withTimeout(TIMEOUT_MS) { active.active.first { it.id == save.id } }
        assertEquals(save.id, navigator.state.value.madeActive)
        // The page stays open, now on the active script.
        assertEquals(save.id, navigator.state.value.browsedId)
        // Leaving the page clears the confirmation.
        navigator.close(focusCard = true)
        assertNull(navigator.state.value.madeActive)
    }

    @Test
    fun `an unknown script can't be made active`() = withNavigator { active, navigator, _ ->
        navigator.open("nope", focusPage = true)
        assertFalse(navigator.makeActive("nope"))
        assertNull(navigator.state.value.madeActive)
        assertEquals(ayn.id, active.active.value.id)
    }

    @Test
    fun `a release alert opens its script's page in Browse without switching`() = withNavigator { active, navigator, selected ->
        // What MainActivity reads from the alert's intent.
        val request = requireNotNull(SectionRequest.of(TopSection.BROWSE.name, save.id))
        assertEquals(TopSection.BROWSE, request.section)
        // What the top screen does with it: open the page, leaving focus on the rail.
        navigator.open(requireNotNull(request.browseProfileId), focusPage = false)
        assertEquals(save.id, navigator.state.value.browsedId)
        assertFalse(navigator.state.value.focusPage)
        assertTrue(selected.isEmpty())
        assertEquals(ayn.id, active.active.value.id)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
