package jr.brian.thorsm.ui.top

import org.junit.Assert.assertEquals
import org.junit.Test

/** A tap on a rail item: the handler the rail keeps from the first composition must still open every section. */
class SectionSelectTest {
    private var shown = TopSection.ACTIVE
    private val opened = mutableListOf<TopSection>()
    private val select = SectionSelect({ shown }) { section ->
        opened += section
        shown = section
    }

    /** What the rail holds: one handler, made while Active was shown, used for every later tap. */
    private val tap: (TopSection) -> Unit = select::select

    @Test
    fun `a tap on Active opens it again after another section was opened`() {
        tap(TopSection.BROWSE)
        tap(TopSection.ACTIVE)
        tap(TopSection.TOOLS)
        tap(TopSection.ACTIVE)
        assertEquals(TopSection.ACTIVE, shown)
        assertEquals(listOf(TopSection.BROWSE, TopSection.ACTIVE, TopSection.TOOLS, TopSection.ACTIVE), opened)
    }

    @Test
    fun `a section shown some other way counts too`() {
        // A notification or a script switch changed the section without the rail.
        shown = TopSection.CODE
        tap(TopSection.CODE)
        tap(TopSection.ACTIVE)
        assertEquals(listOf(TopSection.ACTIVE), opened)
    }

    @Test
    fun `a tap on the shown section opens nothing`() {
        tap(TopSection.ACTIVE)
        tap(TopSection.BROWSE)
        tap(TopSection.BROWSE)
        assertEquals(listOf(TopSection.BROWSE), opened)
    }

    @Test
    fun `references to a local function compare equal whatever they captured, so the handler can't keep the section`() {
        val first = keptSectionHandler(TopSection.ACTIVE, opened)
        val later = keptSectionHandler(TopSection.BROWSE, opened)
        // Compose compares function parameters with equals, so the rail kept [first] and taps on Active did nothing.
        assertEquals(first, later)
        first(TopSection.ACTIVE)
        assertEquals(emptyList<TopSection>(), opened)
    }
}

/** The handler TopScreen made before: a local function that kept the section shown when it was made. */
private fun keptSectionHandler(shown: TopSection, opened: MutableList<TopSection>): (TopSection) -> Unit {
    fun go(section: TopSection) {
        if (section != shown) opened += section
    }
    return ::go
}
