package jr.brian.thorsm.ui.top

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The top screen puts focus back after the tour only when the tour moved it. */
class TourReturnPointTest {

    private val point = TourReturnPoint(TopSection.CODE, inPane = true)

    @Test
    fun `nothing to do when the section and focus are unchanged`() {
        assertFalse(point.needsRestore(TopSection.CODE, screenHasFocus = true))
    }

    @Test
    fun `a step that showed another section is undone`() {
        assertTrue(point.needsRestore(TopSection.SETTINGS, screenHasFocus = true))
    }

    @Test
    fun `a tour that left the section and came back still puts focus back`() {
        assertTrue(point.copy(left = true).needsRestore(TopSection.CODE, screenHasFocus = true))
    }

    @Test
    fun `focus the tour layer took is given back`() {
        assertTrue(point.needsRestore(TopSection.CODE, screenHasFocus = false))
    }
}
