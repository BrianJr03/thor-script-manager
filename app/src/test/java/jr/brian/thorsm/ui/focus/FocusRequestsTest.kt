package jr.brian.thorsm.ui.focus

import androidx.compose.ui.focus.FocusRequester
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

/** A focus request that fails is logged, whether it throws or just returns false. */
@RunWith(RobolectricTestRunner::class)
class FocusRequestsTest {
    @Before
    fun clearLogs() {
        ShadowLog.clear()
    }

    @Test
    fun `a request that lands is true and logs nothing`() {
        val moved = focusOrLog(TAG, logRefused = true, what = { "the button" }) { true }
        assertTrue(moved)
        assertTrue(warnings().isEmpty())
    }

    @Test
    fun `a refused request is false and logged without a throwable`() {
        val moved = focusOrLog(TAG, logRefused = true, what = { "the button" }) { false }
        assertFalse(moved)
        val warning = warnings().single()
        assertTrue(warning.msg.contains("the button"))
        assertNull(warning.throwable)
    }

    @Test
    fun `a request that throws is false and logged with the throwable`() {
        val error = IllegalStateException("not attached")
        val moved = focusOrLog(TAG, logRefused = true, what = { "the button" }) { throw error }
        assertFalse(moved)
        val warning = warnings().single()
        assertTrue(warning.msg.contains("the button"))
        assertEquals(error, warning.throwable)
    }

    @Test
    fun `a retrying caller can leave refusals quiet but still sees throws`() {
        assertFalse(focusOrLog(TAG, logRefused = false, what = { "the button" }) { false })
        assertTrue(warnings().isEmpty())
        assertFalse(focusOrLog(TAG, logRefused = false, what = { "the button" }) { throw IllegalStateException() })
        assertNotNull(warnings().single().throwable)
    }

    @Test
    fun `the control is only named when a warning is written`() {
        var named = 0
        focusOrLog(TAG, logRefused = true, what = { named++; "the button" }) { true }
        assertEquals(0, named)
    }

    @Test
    fun `a requester with no control on screen is false and logged`() {
        // On this Compose version an unattached requester returns false (printing to System.out) instead of throwing.
        assertFalse(FocusRequester().requestFocusOrLog(TAG) { "a missing control" })
        assertTrue(warnings().single().msg.contains("a missing control"))
    }

    // Every line focusOrLog writes is a warning (AppLog.w), so all lines under the tag count.
    private fun warnings() = ShadowLog.getLogsForTag(LOG_TAG).orEmpty()

    private companion object {
        const val TAG = "FocusRequestsTest"
        const val LOG_TAG = "ThorSM/$TAG"
    }
}
