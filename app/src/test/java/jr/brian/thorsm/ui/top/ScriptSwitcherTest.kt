package jr.brian.thorsm.ui.top

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.status.ScriptStatus
import jr.brian.thorsm.ui.code.codeFiles
import jr.brian.thorsm.ui.profileViewModelKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rail with one script and with two: the switcher, the sections each one shows, and per-script state keys. */
class ScriptSwitcherTest {
    private val ayn = AynRamScriptProfile
    private val other = TestProfiles.OTHER

    @Test
    fun `the switcher is hidden with one script`() {
        val state = ScriptSwitcherUiState.of(listOf(ayn), ayn.id, mapOf(ayn.id to ScriptStatus(true, "8.6-auto")), open = true)
        assertFalse(state.visible)
        // Nothing to pick from, so the list never opens.
        assertFalse(state.open)
        assertEquals(ayn.name, state.active?.name)
    }

    @Test
    fun `with two scripts the switcher shows the selected one and lists both`() {
        val state = ScriptSwitcherUiState.of(listOf(ayn, other), other.id, mapOf(ayn.id to ScriptStatus(true, "8.6-auto")), open = true)
        assertTrue(state.visible)
        assertTrue(state.open)
        assertEquals(other.id, state.active?.id)
        assertEquals(listOf(ayn.id, other.id), state.options.map { it.id })
        assertEquals(true, state.options[0].running)
        assertEquals("8.6-auto", state.options[0].version)
        // Not read yet: unknown.
        assertNull(state.options[1].running)
        assertNull(state.options[1].version)
    }

    @Test
    fun `only the scripts whose games need the user are marked, whichever is selected`() {
        val state = ScriptSwitcherUiState.of(listOf(ayn, other), ayn.id, emptyMap(), open = true, gamesToChoose = setOf(other.id))
        assertEquals(listOf(false, true), state.options.map { it.gamesToChoose })
        assertTrue(ScriptSwitcherUiState.of(listOf(ayn, other), ayn.id, emptyMap(), open = true).options.none { it.gamesToChoose })
    }

    @Test
    fun `stepping wraps around both ways, and has nowhere to go with one script`() {
        val ids = listOf("a", "b", "c")
        assertEquals("b", stepProfile(ids, "a", 1))
        assertEquals("a", stepProfile(ids, "c", 1))
        assertEquals("c", stepProfile(ids, "a", -1))
        assertEquals("b", stepProfile(ids, "c", -1))
        // A shown id that is gone steps from the first.
        assertEquals("b", stepProfile(ids, "gone", 1))
        assertNull(stepProfile(listOf("a"), "a", 1))
        assertNull(stepProfile(emptyList(), "a", -1))
    }

    @Test
    fun `AynRamScript keeps every section`() {
        assertEquals(TopSection.entries, TopSection.visibleFor(ayn.capabilities))
    }

    @Test
    fun `sections another script can't support are hidden`() {
        assertEquals(
            // Performance stays: the script's pid file and command line give it the live use card.
            listOf(TopSection.ACTIVE, TopSection.BROWSE, TopSection.CODE, TopSection.PERFORMANCE, TopSection.SETTINGS),
            TopSection.visibleFor(other.capabilities),
        )
    }

    @Test
    fun `L1 and R1 step through the shown sections only, wrapping around`() {
        val shown = TopSection.visibleFor(other.capabilities)
        assertEquals(TopSection.BROWSE, TopSection.ACTIVE.nextIn(shown))
        assertEquals(TopSection.PERFORMANCE, TopSection.CODE.nextIn(shown))
        assertEquals(TopSection.SETTINGS, TopSection.PERFORMANCE.nextIn(shown))
        assertEquals(TopSection.ACTIVE, TopSection.SETTINGS.nextIn(shown))
        assertEquals(TopSection.SETTINGS, TopSection.ACTIVE.previousIn(shown))
        // A hidden section (after a switch) steps to the first shown one.
        assertEquals(TopSection.ACTIVE, TopSection.TOOLS.nextIn(shown))
    }

    @Test
    fun `each script gets its own view models, kept under the same key when switching back`() {
        val control = "jr.brian.thorsm.ui.ControlViewModel"
        val tools = "jr.brian.thorsm.ui.tools.ToolsViewModel"
        assertNotEquals(profileViewModelKey(control, ayn.id), profileViewModelKey(control, other.id))
        assertNotEquals(profileViewModelKey(control, ayn.id), profileViewModelKey(tools, ayn.id))
        assertEquals(profileViewModelKey(control, ayn.id), profileViewModelKey(control, ayn.id))
    }

    @Test
    fun `Code shows each script's own files`() {
        assertEquals(
            listOf("dropcache_run_plus.sh", "dropcache_ctl.sh", "dropcache_body.sh", "dropcache_tuning.sh", "dropcache.conf.example"),
            codeFiles(ayn),
        )
        assertEquals(listOf("other_run.sh", "other_ctl.sh", "other_body.sh", "other_tuning.sh"), codeFiles(other))
    }
}
