package jr.brian.thorsm.ui.top

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Each section remembers the control last used in it, for Right / A on the rail and L1/R1. */
class SectionFocusMemoryTest {
    private val memory = SectionFocusMemory<TopSection, String>()

    @Test
    fun `going back to a section recalls its last control`() {
        memory.show(TopSection.ACTIVE)
        memory.focused("active-restart")
        memory.focused("active-stop")
        memory.show(TopSection.TOOLS)
        memory.focused("tools-report")
        memory.show(TopSection.ACTIVE)
        assertEquals("active-stop", memory.recall(TopSection.ACTIVE))
        assertEquals("tools-report", memory.recall(TopSection.TOOLS))
    }

    @Test
    fun `a section never entered goes to its first control`() {
        memory.show(TopSection.ACTIVE)
        memory.focused("active-restart")
        assertNull(memory.recall(TopSection.CODE))
    }

    @Test
    fun `passing through a section without entering it keeps what it had`() {
        memory.show(TopSection.CODE)
        memory.focused("code-line-12")
        memory.show(TopSection.ACTIVE)
        // L1/R1 or A passes through Code again with no control used there.
        memory.show(TopSection.CODE)
        memory.show(TopSection.SETTINGS)
        assertEquals("code-line-12", memory.recall(TopSection.CODE))
    }

    @Test
    fun `focus before any section is shown is not kept`() {
        memory.focused("stray")
        TopSection.entries.forEach { assertNull(memory.recall(it)) }
    }

    @Test
    fun `another script's sections start fresh`() {
        memory.show(TopSection.TOOLS)
        memory.focused("tools-report")
        memory.forget()
        assertNull(memory.recall(TopSection.TOOLS))
        // Still recording in the section shown.
        memory.focused("tools-games")
        assertEquals("tools-games", memory.recall(TopSection.TOOLS))
    }
}
