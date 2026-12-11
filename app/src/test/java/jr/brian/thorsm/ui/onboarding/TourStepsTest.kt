package jr.brian.thorsm.ui.onboarding

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import jr.brian.thorsm.ui.top.TopSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tour's step list, its next / back math and where the callout goes (ported from Command Panel's tests). */
class TourStepsTest {

    private val layer = Size(1280f, 720f)
    private val callout = Size(420f, 200f)
    private val metrics = TourMetrics(gap = 16f, margin = 16f, minHole = 56f)

    @Test
    fun `the tour opens with a centered welcome`() {
        val first = TOUR_STEPS.first()
        assertNull(first.spot)
        assertNull(first.section)
    }

    @Test
    fun `the tour is short`() {
        assertTrue(tourSteps(deviceReport = false).size in 5..6)
        assertTrue(tourSteps(deviceReport = true).size in 6..7)
    }

    @Test
    fun `the device report step shows only for a script that asks for reports, in Tools on the Report card`() {
        val without = tourSteps(deviceReport = false)
        val with = tourSteps(deviceReport = true)
        assertEquals(without.size + 1, with.size)
        assertTrue(without.none { it.deviceReportOnly || it.spot == TourSpot.REPORT })
        val report = with.single { it.deviceReportOnly }
        assertEquals(TopSection.TOOLS, report.section)
        assertEquals(TourSpot.REPORT, report.spot)
        // Right after the Tools step, and the rest in the same order.
        assertEquals(with.indexOfFirst { it.spot == TourSpot.TOOLS } + 1, with.indexOf(report))
        assertEquals(without, with - report)
        assertEquals(TOUR_STEPS, with)
    }

    @Test
    fun `every step has its own title and body`() {
        for (step in TOUR_STEPS) {
            assertNotEquals(0, step.titleRes)
            assertNotEquals(0, step.bodyRes)
            step.controls.forEach {
                assertNotEquals(0, it.glyphRes)
                assertNotEquals(0, it.labelRes)
            }
        }
        assertEquals(TOUR_STEPS.size, TOUR_STEPS.map { it.titleRes }.distinct().size)
        assertEquals(TOUR_STEPS.size, TOUR_STEPS.map { it.bodyRes }.distinct().size)
    }

    @Test
    fun `the tour lights the rail, the switcher, the panel, Tools, the report and Replay`() {
        assertEquals(
            listOf(TourSpot.RAIL, TourSpot.SWITCHER, TourSpot.PANEL, TourSpot.TOOLS, TourSpot.REPORT, TourSpot.REPLAY_TOUR),
            TOUR_STEPS.mapNotNull { it.spot },
        )
    }

    @Test
    fun `an in-pane spot comes with the section it lives in`() {
        val home = mapOf(
            TourSpot.TOOLS to TopSection.TOOLS,
            TourSpot.REPORT to TopSection.TOOLS,
            TourSpot.REPLAY_TOUR to TopSection.SETTINGS,
        )
        for (step in TOUR_STEPS) {
            val spot = step.spot ?: continue
            if (spot.inPane) assertEquals(home.getValue(spot), step.section)
        }
    }

    @Test
    fun `the tour ends in Settings on Replay`() {
        val last = TOUR_STEPS.last()
        assertEquals(TopSection.SETTINGS, last.section)
        assertEquals(TourSpot.REPLAY_TOUR, last.spot)
    }

    @Test
    fun `no two steps light the same spot in the same section`() {
        val lit = TOUR_STEPS.filter { it.spot != null }.map { it.section to it.spot }
        assertEquals(lit.distinct(), lit)
    }

    @Test
    fun `step sections exist on the rail`() {
        for (step in TOUR_STEPS) {
            step.section?.let { assertTrue(it in TopSection.entries) }
        }
    }

    @Test
    fun `next walks forward and ends after the last step`() {
        assertEquals(1, tourNextStep(0, 3))
        assertEquals(2, tourNextStep(1, 3))
        assertNull(tourNextStep(2, 3))
    }

    @Test
    fun `back walks back and leaves on the first step`() {
        assertEquals(1, tourBackStep(2))
        assertEquals(0, tourBackStep(1))
        assertNull(tourBackStep(0))
    }

    @Test
    fun `a step without a spot centers the callout`() {
        val placement = placeCallout(null, inPane = true, layer = layer, callout = callout, metrics = metrics)
        assertNull(placement.hole)
        assertEquals(Offset((1280f - 420f) / 2, (720f - 200f) / 2), placement.callout)
    }

    @Test
    fun `before the layer is measured the callout is centered`() {
        val hole = Rect(0f, 0f, 100f, 100f)
        val placement = placeCallout(hole, inPane = true, layer = Size.Zero, callout = callout, metrics = metrics)
        assertNull(placement.hole)
    }

    @Test
    fun `a rail spot puts the callout beside it, vertically centered on it`() {
        val rail = Rect(0f, 0f, 220f, 720f)
        val placement = placeCallout(rail, inPane = false, layer = layer, callout = callout, metrics = metrics)
        assertEquals(rail, placement.hole)
        assertEquals(220f + 16f, placement.callout.x)
        assertEquals((720f - 200f) / 2, placement.callout.y)
    }

    @Test
    fun `a spot on the right edge puts the callout to its left`() {
        val panel = Rect(900f, 0f, 1280f, 720f)
        val placement = placeCallout(panel, inPane = false, layer = layer, callout = callout, metrics = metrics)
        assertEquals(900f - 16f - 420f, placement.callout.x)
    }

    @Test
    fun `a pane spot with room below puts the callout under it`() {
        val card = Rect(400f, 100f, 800f, 200f)
        val placement = placeCallout(card, inPane = true, layer = layer, callout = callout, metrics = metrics)
        assertEquals(card, placement.hole)
        assertEquals(200f + 16f, placement.callout.y)
        assertEquals(600f - 210f, placement.callout.x)
    }

    @Test
    fun `a pane spot near the bottom puts the callout above it`() {
        val card = Rect(400f, 500f, 800f, 650f)
        val placement = placeCallout(card, inPane = true, layer = layer, callout = callout, metrics = metrics)
        assertEquals(500f - 16f - 200f, placement.callout.y)
    }

    @Test
    fun `a tall pane spot is cut short so the callout fits under it`() {
        val list = Rect(400f, 40f, 800f, 700f)
        val placement = placeCallout(list, inPane = true, layer = layer, callout = callout, metrics = metrics)
        val hole = assertNotNullAndGet(placement.hole)
        assertEquals(720f - 16f - 200f - 16f, hole.bottom)
        assertEquals(hole.bottom + 16f, placement.callout.y)
    }

    @Test
    fun `a pane spot low on the screen is cut at the top so the callout fits above it`() {
        // A tall callout (large font): room neither above nor below the card, nor under a card cut at the bottom.
        val card = Rect(400f, 300f, 800f, 700f)
        val tall = Size(420f, 400f)
        val placement = placeCallout(card, inPane = true, layer = layer, callout = tall, metrics = metrics)
        val hole = assertNotNullAndGet(placement.hole)
        assertEquals(16f + 400f + 16f, hole.top)
        assertEquals(700f, hole.bottom)
        assertEquals(16f, placement.callout.y)
    }

    @Test
    fun `the callout stays inside the margins near an edge`() {
        val card = Rect(1200f, 100f, 1270f, 160f)
        val placement = placeCallout(card, inPane = true, layer = layer, callout = callout, metrics = metrics)
        assertEquals(1280f - 420f - 16f, placement.callout.x)
    }

    @Test
    fun `targets join the rects of every node of a spot`() {
        val targets = TourTargets()
        targets.put("a", TourSpot.RAIL, Rect(0f, 0f, 100f, 50f))
        targets.put("b", TourSpot.RAIL, Rect(0f, 60f, 120f, 100f))
        assertEquals(Rect(0f, 0f, 120f, 100f), targets.rectOf(TourSpot.RAIL))
        targets.remove("a")
        targets.remove("b")
        assertNull(targets.rectOf(TourSpot.RAIL))
    }

    private fun assertNotNullAndGet(rect: Rect?): Rect {
        assertNotNull(rect)
        return rect!!
    }
}
