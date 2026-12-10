package jr.brian.thorsm.ui.onboarding

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the tour may start on its own and when a running tour shows. */
class TourArbiterTest {

    private val open = TourGate(storageReady = true)

    @Test
    fun `auto start waits for the storage gate`() {
        assertFalse(TourArbiter.shouldAutoStart(true, seen = false, running = false, autoStarted = false, gate = TourGate()))
        assertTrue(TourArbiter.shouldAutoStart(true, seen = false, running = false, autoStarted = false, gate = open))
    }

    @Test
    fun `auto start needs the flag on`() {
        assertFalse(TourArbiter.shouldAutoStart(false, seen = false, running = false, autoStarted = false, gate = open))
    }

    @Test
    fun `a seen tour, or one not read yet, doesn't start on its own`() {
        assertFalse(TourArbiter.shouldAutoStart(true, seen = true, running = false, autoStarted = false, gate = open))
        assertFalse(TourArbiter.shouldAutoStart(true, seen = null, running = false, autoStarted = false, gate = open))
    }

    @Test
    fun `it starts on its own once`() {
        assertFalse(TourArbiter.shouldAutoStart(true, seen = false, running = true, autoStarted = false, gate = open))
        assertFalse(TourArbiter.shouldAutoStart(true, seen = false, running = false, autoStarted = true, gate = open))
    }

    @Test
    fun `a dialog doesn't stop it starting, only showing`() {
        val update = open.copy(updateDialogUp = true)
        assertTrue(TourArbiter.shouldAutoStart(true, seen = false, running = false, autoStarted = false, gate = update))
        assertFalse(TourArbiter.isVisible(running = true, gate = update))
    }

    @Test
    fun `a running tour shows only with nothing in its way`() {
        assertTrue(TourArbiter.isVisible(running = true, gate = open))
        assertFalse(TourArbiter.isVisible(running = false, gate = open))
        assertFalse(TourArbiter.isVisible(running = true, gate = TourGate()))
        assertFalse(TourArbiter.isVisible(running = true, gate = open.copy(updateDialogUp = true)))
        assertFalse(TourArbiter.isVisible(running = true, gate = open.copy(trustPromptUp = true)))
    }

    @Test
    fun `auto start is on, so everyone sees the tour once`() {
        assertTrue(TOUR_AUTO_START)
    }
}
