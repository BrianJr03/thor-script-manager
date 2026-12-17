package jr.brian.thorsm.system

import jr.brian.thorsm.system.ScriptToastReceiver.Companion.MAX_LENGTH
import jr.brian.thorsm.system.ScriptToastReceiver.Companion.toastText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScriptToastReceiverTest {
    @Test
    fun `missing or blank text shows nothing`() {
        listOf(null, "", "   ", "\n\t ").forEach { assertNull(it, toastText(it)) }
    }

    @Test
    fun `text is trimmed`() {
        assertEquals("Mario Kart World is ready in Banana Native", toastText("  Mario Kart World is ready in Banana Native \n"))
    }

    @Test
    fun `text at the cap is kept whole`() {
        val text = "a".repeat(MAX_LENGTH)
        assertEquals(text, toastText(text))
    }

    @Test
    fun `long text is capped`() {
        assertEquals("a".repeat(MAX_LENGTH), toastText("a".repeat(MAX_LENGTH + 50)))
    }

    @Test
    fun `cap does not split a surrogate pair`() {
        val text = "a".repeat(MAX_LENGTH - 1) + "🎮" + "b"
        assertEquals("a".repeat(MAX_LENGTH - 1), toastText(text))
    }
}
