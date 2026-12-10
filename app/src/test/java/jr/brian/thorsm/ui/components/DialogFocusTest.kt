package jr.brian.thorsm.ui.components

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which button a dialog focuses first, and how it keeps asking until focus lands. */
class DialogFocusTest {
    @Test
    fun `focus starts on confirm for an ordinary dialog`() {
        assertFalse(dismissTakesFocus(ButtonKind.Primary, ButtonKind.Secondary, focusDismiss = false))
        assertFalse(dismissTakesFocus(ButtonKind.Secondary, null, focusDismiss = false))
    }

    @Test
    fun `a destructive confirm sends focus to the safe dismiss`() {
        // Uninstall, Delete: Cancel first.
        assertTrue(dismissTakesFocus(ButtonKind.Danger, ButtonKind.Secondary, focusDismiss = false))
    }

    @Test
    fun `a destructive dismiss never takes first focus on its own`() {
        // A version's actions: Start, with Delete as the other button.
        assertFalse(dismissTakesFocus(ButtonKind.Primary, ButtonKind.Danger, focusDismiss = false))
        assertFalse(dismissTakesFocus(ButtonKind.Danger, ButtonKind.Danger, focusDismiss = false))
    }

    @Test
    fun `asking for the dismiss button wins, when there is one`() {
        assertTrue(dismissTakesFocus(ButtonKind.Primary, ButtonKind.Secondary, focusDismiss = true))
        assertFalse(dismissTakesFocus(ButtonKind.Danger, null, focusDismiss = true))
    }

    @Test
    fun `requests until focus lands`() = runTest {
        var requests = 0
        var frames = 0
        val focused = requestUntilFocused(isFocused = { requests >= 3 }, request = { requests++ }, awaitFrame = { frames++ })
        assertTrue(focused)
        assertEquals(3, requests)
        assertEquals(3, frames)
    }

    @Test
    fun `no request when focus is already there`() = runTest {
        var requests = 0
        assertTrue(requestUntilFocused(isFocused = { true }, request = { requests++ }, awaitFrame = {}))
        assertEquals(0, requests)
    }

    @Test
    fun `gives up after the last attempt`() = runTest {
        var requests = 0
        assertFalse(requestUntilFocused(isFocused = { false }, request = { requests++ }, awaitFrame = {}, attempts = 4))
        assertEquals(4, requests)
    }
}
