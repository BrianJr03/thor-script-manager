package jr.brian.thorsm.ui.theme

import android.content.Context
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Reduced motion follows the system's animator duration scale live, and turns the tour's springs and pulse off. */
@RunWith(RobolectricTestRunner::class)
class ReducedMotionTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()

    @After
    fun restoreScale() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    @Test
    fun `only a zero scale is reduced motion`() {
        assertTrue(isReducedMotion(0f))
        assertFalse(isReducedMotion(0.5f))
        assertFalse(isReducedMotion(1f))
    }

    @Test
    fun `reduced motion snaps the tour's springs and stops the pulse`() {
        val reduced = ThorSmMotion(reduced = true)
        assertTrue(reduced.spotlight<Float>() is SnapSpec)
        assertTrue(reduced.callout<Float>() is SnapSpec)
        assertTrue(reduced.tourEnter<Float>() is SnapSpec)
        assertTrue(reduced.stepSlide<Float>() is SnapSpec)
        assertFalse(reduced.tourPulse)
        assertEquals(0f, reduced.stepSlideFraction)

        val full = ThorSmMotion(reduced = false)
        assertTrue(full.spotlight<Float>() is SpringSpec)
        assertTrue(full.callout<Float>() is SpringSpec)
        assertTrue(full.tourPulse)
    }

    @Test
    fun `turning animations off and on is picked up without a restart`() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        var reduced = true
        rule.setContent {
            val live by rememberReducedMotion()
            reduced = live
        }
        rule.waitForIdle()
        assertFalse(reduced)

        setScale(0f)
        assertTrue(reduced)

        setScale(1f)
        assertFalse(reduced)
    }

    private fun setScale(scale: Float) {
        val resolver = context.contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
        resolver.notifyChange(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), null)
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
    }
}
