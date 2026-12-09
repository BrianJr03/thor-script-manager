package jr.brian.thorsm.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where the scrollbar beside long text draws its thumb. */
class ScrollbarThumbTest {
    @Test
    fun `no thumb when the text fits or is not measured yet`() {
        assertNull(scrollbarThumb(viewport = 300f, maxScroll = 0, scroll = 0, minLength = 40f))
        assertNull(scrollbarThumb(viewport = 300f, maxScroll = Int.MAX_VALUE, scroll = 0, minLength = 40f))
        assertNull(scrollbarThumb(viewport = 0f, maxScroll = 100, scroll = 0, minLength = 40f))
    }

    @Test
    fun `the thumb is the share of the text on screen and follows the scroll`() {
        // 300 on screen of 900 in all: a third.
        assertEquals(ScrollbarThumb(top = 0f, length = 100f), scrollbarThumb(viewport = 300f, maxScroll = 600, scroll = 0, minLength = 40f))
        assertEquals(ScrollbarThumb(top = 100f, length = 100f), scrollbarThumb(300f, 600, 300, 40f))
        assertEquals(ScrollbarThumb(top = 200f, length = 100f), scrollbarThumb(300f, 600, 600, 40f))
    }

    @Test
    fun `very long text keeps a thumb big enough to see`() {
        val thumb = scrollbarThumb(viewport = 300f, maxScroll = 100_000, scroll = 100_000, minLength = 40f)
        assertEquals(ScrollbarThumb(top = 260f, length = 40f), thumb)
    }
}
