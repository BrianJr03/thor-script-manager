package jr.brian.thorsm.ui.top

import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.profile.capabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rail's order (the enum's), L1/R1 through it, and the requests that open a section from outside. */
class TopSectionTest {
    private val all = TopSection.entries

    @Test
    fun `the rail runs A to Z with Uninstall last`() {
        assertEquals(
            listOf(
                TopSection.ACTIVE, TopSection.BROWSE, TopSection.CODE, TopSection.PERFORMANCE,
                TopSection.SETTINGS, TopSection.TOOLS, TopSection.UNINSTALL,
            ),
            all,
        )
        assertEquals(TopSection.BROWSE, all[1])
        assertEquals(TopSection.UNINSTALL, all.last())
        val alphabetical = all.dropLast(1)
        assertEquals(alphabetical.sortedBy { it.name }, alphabetical)
        assertEquals(alphabetical.sortedBy { it.route }, alphabetical)
    }

    @Test
    fun `every script shows Browse, second on the rail`() {
        (ProfileRegistry.BUILT_IN + TestProfiles.OTHER).forEach { profile ->
            val shown = TopSection.visibleFor(profile.capabilities)
            assertTrue(profile.id, TopSection.BROWSE in shown)
            assertEquals(profile.id, TopSection.BROWSE, shown[1])
            // Hiding sections never reorders the rest.
            assertEquals(profile.id, all.filter { it in shown }, shown)
        }
    }

    @Test
    fun `SaveScript shows Performance for its event log and its live use`() {
        val caps = SaveScriptProfile.capabilities
        assertTrue(caps.performanceLog)
        assertTrue(TopSection.PERFORMANCE in TopSection.visibleFor(caps))
        val noProcess = SaveScriptProfile.copy(runtime = SaveScriptProfile.runtime.copy(pidFile = null)).capabilities
        assertTrue(TopSection.PERFORMANCE in TopSection.visibleFor(noProcess))
        val neither = SaveScriptProfile.copy(runtime = SaveScriptProfile.runtime.copy(pidFile = null, logFormat = null)).capabilities
        assertFalse(TopSection.PERFORMANCE in TopSection.visibleFor(neither))
    }

    @Test
    fun `L1 and R1 step through the whole rail in order, wrapping around`() {
        all.zipWithNext().forEach { (before, after) ->
            assertEquals(after, before.nextIn(all))
            assertEquals(before, after.previousIn(all))
        }
        assertEquals(TopSection.BROWSE, TopSection.ACTIVE.nextIn(all))
        assertEquals(TopSection.ACTIVE, TopSection.BROWSE.previousIn(all))
        assertEquals(TopSection.UNINSTALL, TopSection.TOOLS.nextIn(all))
        assertEquals(TopSection.ACTIVE, TopSection.UNINSTALL.nextIn(all))
        assertEquals(TopSection.UNINSTALL, TopSection.ACTIVE.previousIn(all))
    }

    @Test
    fun `a request for Browse names the script whose page to open`() {
        assertEquals(SectionRequest(TopSection.BROWSE, "savescript"), SectionRequest.of("BROWSE", "savescript"))
        assertEquals(SectionRequest(TopSection.BROWSE), SectionRequest.of("BROWSE", null))
    }

    @Test
    fun `an alert from before Browse still opens its script's page`() {
        assertEquals(SectionRequest(TopSection.BROWSE, "aynramscript"), SectionRequest.of("VERSIONS", "aynramscript"))
    }

    @Test
    fun `other sections ignore the script, and unknown ones open nothing`() {
        assertEquals(SectionRequest(TopSection.CODE), SectionRequest.of("CODE", "savescript"))
        assertNull(SectionRequest.of(null, "savescript"))
        assertNull(SectionRequest.of("NOPE", null))
    }

    @Test
    fun `the bottom screen's games note asks for a picker that keeps the focus`() {
        assertEquals(SectionRequest(TopSection.ACTIVE, gamesPicker = true), SectionRequest.of("ACTIVE", null, gamesPicker = true))
        // Anything else still puts focus on the section's rail item.
        assertFalse(requireNotNull(SectionRequest.of("ACTIVE", null)).gamesPicker)
    }
}
