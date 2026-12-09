package jr.brian.thorsm.ui.focus

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The right stick's axis-to-scroll curve, and which registered scrollable it drives. */
@OptIn(ExperimentalCoroutinesApi::class)
class RightStickScrollTest {
    private val dz = RightStickCurve.DEAD_ZONE

    // Curve

    @Test
    fun `a resting or barely moved stick does not scroll`() {
        listOf(0f, 0.05f, -0.1f, dz, -dz).forEach { assertEquals("axis $it", 0f, RightStickCurve.speedFactor(it), 0f) }
    }

    @Test
    fun `down scrolls down and up scrolls up`() {
        assertTrue(RightStickCurve.speedFactor(0.6f) > 0f)
        assertTrue(RightStickCurve.speedFactor(-0.6f) < 0f)
        assertEquals(RightStickCurve.speedFactor(0.6f), -RightStickCurve.speedFactor(-0.6f), 0f)
    }

    @Test
    fun `full tilt is full speed and readings past the edge are clamped`() {
        assertEquals(1f, RightStickCurve.speedFactor(1f), 1e-6f)
        assertEquals(-1f, RightStickCurve.speedFactor(-1f), 1e-6f)
        assertEquals(1f, RightStickCurve.speedFactor(1.3f), 1e-6f)
    }

    @Test
    fun `speed grows with the square of the tilt past the dead zone`() {
        val halfway = dz + (1f - dz) / 2
        assertEquals(0.25f, RightStickCurve.speedFactor(halfway), 1e-5f)
        val readings = (0..20).map { RightStickCurve.speedFactor(it / 20f) }
        assertEquals(readings.sorted(), readings)
        // Just past the dead zone stays slow enough to read along.
        assertTrue(RightStickCurve.speedFactor(dz + 0.05f) < 0.01f)
    }

    @Test
    fun `a bad reading does not scroll`() {
        assertEquals(0f, RightStickCurve.speedFactor(Float.NaN), 0f)
    }

    @Test
    fun `a frame scrolls speed times time`() {
        val sixtieth = 1_000_000_000L / 60
        assertEquals(12f, RightStickCurve.frameDelta(1f, sixtieth, 720f), 0.01f)
        assertEquals(-3f, RightStickCurve.frameDelta(-0.25f, sixtieth, 720f), 0.01f)
    }

    @Test
    fun `released stick and odd frames scroll nothing or a capped step`() {
        assertEquals(0f, RightStickCurve.frameDelta(0f, 16_000_000L, 720f), 0f)
        assertEquals(0f, RightStickCurve.frameDelta(1f, -5L, 720f), 0f)
        val stalled = RightStickCurve.frameDelta(1f, 2_000_000_000L, 720f)
        assertEquals(RightStickCurve.frameDelta(1f, RightStickCurve.MAX_FRAME_NANOS, 720f), stalled, 0f)
    }

    // Targets

    private val window = Any()
    private val dialog = Any()

    @Test
    fun `with no target the stick does nothing`() {
        val stick = RightStickScroll()
        stick.onAxis(window, 1f)
        assertNull(stick.activeTarget.value)
        assertEquals(0f, stick.speed.value, 0f)
    }

    @Test
    fun `a registered target is driven while the stick is held and stops on release`() {
        val stick = RightStickScroll()
        val notes = Any()
        stick.register(notes) { window }
        stick.onAxis(window, 0.9f)
        assertTrue(stick.isDriving(notes))
        stick.onAxis(window, 0.02f)
        assertFalse(stick.isDriving(notes))
        stick.onAxis(window, -1f)
        assertTrue(stick.isDriving(notes))
        stick.release()
        assertFalse(stick.isDriving(notes))
    }

    @Test
    fun `the last registered target wins and the one under it comes back when it leaves`() {
        val stick = RightStickScroll()
        val code = Any()
        val notes = Any()
        stick.register(code) { window }
        stick.register(notes) { dialog }
        assertSame(notes, stick.activeTarget.value)
        stick.onAxis(dialog, 1f)
        assertTrue(stick.isDriving(notes))
        assertFalse(stick.isDriving(code))

        stick.unregister(notes)
        assertSame(code, stick.activeTarget.value)
        // The new target starts still, even though the stick was held for the old one.
        assertFalse(stick.isDriving(code))
    }

    @Test
    fun `input from another window does not scroll the active target`() {
        val stick = RightStickScroll()
        val code = Any()
        stick.register(code) { window }
        stick.onAxis(dialog, 1f)
        assertFalse(stick.isDriving(code))
    }

    @Test
    fun `the window is looked up when input arrives`() {
        val stick = RightStickScroll()
        val notes = Any()
        var root: Any = Any()
        stick.register(notes) { root }
        root = dialog
        stick.onAxis(dialog, 1f)
        assertTrue(stick.isDriving(notes))
    }

    @Test
    fun `unregistering a target under the top one keeps the top one running`() {
        val stick = RightStickScroll()
        val code = Any()
        val notes = Any()
        stick.register(code) { window }
        stick.register(notes) { window }
        stick.onAxis(window, 1f)
        stick.unregister(code)
        assertSame(notes, stick.activeTarget.value)
        assertTrue(stick.isDriving(notes))
        stick.unregister(notes)
        assertNull(stick.activeTarget.value)
        assertEquals(0f, stick.speed.value, 0f)
    }

    @Test
    fun `registering again moves a target back on top`() {
        val stick = RightStickScroll()
        val code = Any()
        val notes = Any()
        stick.register(code) { window }
        stick.register(notes) { window }
        stick.register(code) { window }
        assertSame(code, stick.activeTarget.value)
        stick.unregister(code)
        assertSame(notes, stick.activeTarget.value)
    }

    @Test
    fun `awaitDriving waits for a tilt on its own target`() = runTest {
        val stick = RightStickScroll()
        val notes = Any()
        stick.register(notes) { window }
        val waiting = async { stick.awaitDriving(notes) }
        runCurrent()
        stick.onAxis(window, 0.1f)
        runCurrent()
        assertFalse(waiting.isCompleted)
        stick.onAxis(window, 0.7f)
        runCurrent()
        assertTrue(waiting.isCompleted)
    }
}
