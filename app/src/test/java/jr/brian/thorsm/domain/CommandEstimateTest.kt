package jr.brian.thorsm.domain

import jr.brian.thorsm.domain.CommandEstimate.Scale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandEstimateTest {
    @Test
    fun `no runs means no estimate`() {
        assertNull(CommandEstimate.medianMs(emptyList()))
        assertNull(CommandEstimate.of(null))
    }

    @Test
    fun `the median of an odd count is the middle run`() {
        assertEquals(60_000L, CommandEstimate.medianMs(listOf(90_000L, 30_000L, 60_000L)))
    }

    @Test
    fun `the median of an even count is between the middle two`() {
        assertEquals(50_000L, CommandEstimate.medianMs(listOf(40_000L, 70_000L, 60_000L, 10_000L)))
    }

    @Test
    fun `one slow run doesn't move the median far`() {
        assertEquals(61_000L, CommandEstimate.medianMs(listOf(58_000L, 60_000L, 62_000L, 61_000L, 600_000L)))
    }

    @Test
    fun `under two seconds shows nothing`() {
        assertNull(CommandEstimate.of(1_999L))
    }

    @Test
    fun `under ten seconds shows whole seconds`() {
        assertEquals(CommandEstimate(2, Scale.SECONDS), CommandEstimate.of(2_000L))
        assertEquals(CommandEstimate(7, Scale.SECONDS), CommandEstimate.of(7_400L))
        assertEquals(CommandEstimate(10, Scale.SECONDS), CommandEstimate.of(9_600L))
    }

    @Test
    fun `under a minute rounds to five seconds`() {
        assertEquals(CommandEstimate(10, Scale.SECONDS), CommandEstimate.of(12_000L))
        assertEquals(CommandEstimate(15, Scale.SECONDS), CommandEstimate.of(13_000L))
        assertEquals(CommandEstimate(45, Scale.SECONDS), CommandEstimate.of(46_000L))
        assertEquals(CommandEstimate(55, Scale.SECONDS), CommandEstimate.of(57_000L))
    }

    @Test
    fun `about a minute and more shows minutes`() {
        assertEquals(CommandEstimate(1, Scale.MINUTES), CommandEstimate.of(58_000L))
        assertEquals(CommandEstimate(1, Scale.MINUTES), CommandEstimate.of(61_000L))
        assertEquals(CommandEstimate(1, Scale.MINUTES), CommandEstimate.of(89_000L))
        assertEquals(CommandEstimate(2, Scale.MINUTES), CommandEstimate.of(90_000L))
        assertEquals(CommandEstimate(10, Scale.MINUTES), CommandEstimate.of(600_000L))
    }

    @Test
    fun `recording keeps the last five runs`() {
        val kept = (1L..6L).fold(emptyList<Long>()) { runs, s -> CommandEstimate.recorded(runs, s * 10_000L) }
        assertEquals(listOf(20_000L, 30_000L, 40_000L, 50_000L, 60_000L), kept)
    }

    @Test
    fun `a run under two seconds isn't kept`() {
        assertEquals(listOf(30_000L), CommandEstimate.recorded(listOf(30_000L), 1_500L))
    }
}
