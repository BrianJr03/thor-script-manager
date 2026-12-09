package jr.brian.thorsm.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the AynRamScript chart colors to their pre-palette values, so Performance looks the same. */
class ThorSmColorsTest {
    @Test
    fun darkAliasesKeepTheirColors() {
        val c = ThorSmColors.Dark
        assertEquals(Color(0xFF70E7FF), c.cache)
        assertEquals(Color(0xFFEE188C), c.pressure)
        assertEquals(Color(0xFFE26E01), c.normalFree)
        assertEquals(Color(0xFFF6A6A6), c.drop)
        assertEquals(Color(0xFFB8A9FF), c.plus)
        assertEquals(c.ram, c.seriesPalette.first())
    }

    @Test
    fun lightAliasesKeepTheirColors() {
        val c = ThorSmColors.Light
        assertEquals(Color(0xFF0A8FB0), c.cache)
        assertEquals(Color(0xFFC2106F), c.pressure)
        assertEquals(Color(0xFFB45500), c.normalFree)
        assertEquals(Color(0xFFC9303A), c.drop)
        assertEquals(Color(0xFF5B4FE0), c.plus)
        assertEquals(c.ram, c.seriesPalette.first())
    }

    @Test
    fun palettesMatchAcrossThemesAndHaveNoRepeats() {
        listOf(ThorSmColors.Dark, ThorSmColors.Light).forEach { c ->
            assertEquals(c.seriesPalette.size, c.seriesPalette.distinct().size)
            assertEquals(c.markerPalette.size, c.markerPalette.distinct().size)
            assertTrue(c.seriesPalette.size >= MIN_SERIES)
        }
        assertEquals(ThorSmColors.Dark.seriesPalette.size, ThorSmColors.Light.seriesPalette.size)
        assertEquals(ThorSmColors.Dark.markerPalette.size, ThorSmColors.Light.markerPalette.size)
    }

    @Test
    fun indexWrapsAround() {
        val c = ThorSmColors.Dark
        assertEquals(c.seriesPalette[0], c.series(c.seriesPalette.size))
        assertEquals(c.markerPalette[1], c.marker(c.markerPalette.size + 1))
    }

    private companion object {
        const val MIN_SERIES = 6
    }
}
