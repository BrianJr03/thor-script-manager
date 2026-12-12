package jr.brian.thorsm.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Color tokens. [Dark] is Command Panel's companion style (its CompanionPalette.Default on the stock TccColors) with an
 * ice-blue accent; its [onAccent] is dark ink, which reads on the accent, [danger] and [ram] fills. [ram] is TccColors'
 * RAM ring green, the accent for memory charts. Chart colors live in [seriesPalette] and [markerPalette]; the
 * AynRamScript names ([cache], [pressure], [normalFree], [drop], [plus]) are aliases into them.
 */
@Immutable
data class ThorSmColors(
    val bg: Color,
    val rail: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val border: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentFocused: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    /** TccColors' RAM green: free memory and memory accents. */
    val ram: Color,
    val ramSoft: Color,
    /**
     * Line colors for chart series, in the order a screen should hand them out. Every entry keeps at least 3:1
     * contrast on [surface] and [surfaceHigh], and neighbors differ in hue so adjacent series stay apart.
     */
    val seriesPalette: List<Color>,
    /** Colors for vertical event markers on charts, in order. Same contrast rule as [seriesPalette]. */
    val markerPalette: List<Color>,
    val focusRing: Color,
    /**
     * Drawn as a thin band just inside [focusRing], so the ring reads on any fill, even [accent] (a selected chip):
     * dark ink under the light ring in dark mode, white under the dark ring in light mode.
     */
    val focusGap: Color,
    /** The onboarding tour's dimming layer around the spotlight. */
    val scrim: Color,
    val isDark: Boolean,
) {
    /** File cache series (AynRamScript). */
    val cache: Color get() = seriesPalette[SERIES_CACHE]

    /** PSI series (AynRamScript). */
    val pressure: Color get() = seriesPalette[SERIES_PRESSURE]

    /** Free outside Movable series (AynRamScript). */
    val normalFree: Color get() = seriesPalette[SERIES_NORMAL_FREE]

    /** A script's own CPU use (Performance). */
    val cpu: Color get() = seriesPalette[SERIES_CPU]

    /** A script's own memory, not the device's (Performance). */
    val processMemory: Color get() = seriesPalette[SERIES_PROCESS_MEMORY]

    /** Drop markers (AynRamScript). */
    val drop: Color get() = markerPalette[MARKER_DROP]

    /** Plus online markers (AynRamScript). */
    val plus: Color get() = markerPalette[MARKER_PLUS]

    /** The [seriesPalette] color for series [index], wrapping around when there are more series than colors. */
    fun series(index: Int): Color = seriesPalette[index.mod(seriesPalette.size)]

    /** The [markerPalette] color for marker kind [index], wrapping around. */
    fun marker(index: Int): Color = markerPalette[index.mod(markerPalette.size)]

    companion object {
        private const val SERIES_CACHE = 1
        private const val SERIES_PRESSURE = 2
        private const val SERIES_NORMAL_FREE = 3
        private const val SERIES_CPU = 5
        private const val SERIES_PROCESS_MEMORY = 6
        private const val MARKER_DROP = 0
        private const val MARKER_PLUS = 1
        /** How much the tour's scrim dims the screen around the spotlight. */
        private const val SCRIM_ALPHA = 0.66f

        private val RamGreen = Color(0xFF76CA40)
        private val DarkInk = Color(0xFF0D0E12)

        val Dark = ThorSmColors(
            bg = DarkInk,
            rail = Color(0xFF0A0B0E),
            surface = Color(0xFF16181F),
            surfaceHigh = Color(0xFF20232C),
            border = Color(0xFF262A34),
            accent = Color(0xFF5AA9FF),
            accentSoft = Color(0x285AA9FF),
            accentFocused = Color(0xFF8AC2FF),
            onAccent = DarkInk,
            textPrimary = Color(0xFFF1F2F6),
            textSecondary = Color(0xFF9AA1B2),
            textTertiary = Color(0xFF666D7E),
            danger = Color(0xFFF26069),
            success = Color(0xFF53D483),
            warning = Color(0xFFE2A93B),
            ram = RamGreen,
            ramSoft = Color(0x3376CA40),
            seriesPalette = listOf(
                RamGreen,
                Color(0xFF70E7FF),
                Color(0xFFEE188C),
                Color(0xFFE26E01),
                Color(0xFFF5C542),
                Color(0xFFA78BFA),
                Color(0xFF5B9DFF),
                Color(0xFF4FD1B5),
            ),
            markerPalette = listOf(
                Color(0xFFF6A6A6),
                Color(0xFFB8A9FF),
                Color(0xFF70E7FF),
                Color(0xFFF5C542),
            ),
            focusRing = Color(0xFFF1F2F6),
            focusGap = DarkInk,
            scrim = Color.Black.copy(alpha = SCRIM_ALPHA),
            isDark = true,
        )

        val Light = ThorSmColors(
            bg = Color(0xFFF4F4F6),
            rail = Color(0xFFE9E9EE),
            surface = Color(0xFFFFFFFF),
            surfaceHigh = Color(0xFFEDEDF2),
            border = Color(0xFFD5D5DC),
            accent = Color(0xFF5B4FE0),
            accentSoft = Color(0x1F5B4FE0),
            accentFocused = Color(0xFF4A3FCC),
            onAccent = Color.White,
            textPrimary = Color(0xFF1A1B20),
            textSecondary = Color(0xFF4F5566),
            textTertiary = Color(0xFF7D8394),
            danger = Color(0xFFC9303A),
            success = Color(0xFF1E9B50),
            warning = Color(0xFFA86F00),
            ram = Color(0xFF3F8F16),
            ramSoft = Color(0x333F8F16),
            seriesPalette = listOf(
                Color(0xFF3F8F16),
                Color(0xFF0A8FB0),
                Color(0xFFC2106F),
                Color(0xFFB45500),
                Color(0xFF8C6A00),
                Color(0xFF6D4BD8),
                Color(0xFF1F5FD6),
                Color(0xFF0B7F6B),
            ),
            markerPalette = listOf(
                Color(0xFFC9303A),
                Color(0xFF5B4FE0),
                Color(0xFF0A8FB0),
                Color(0xFF8C6A00),
            ),
            focusRing = Color(0xFF1A1B20),
            focusGap = Color.White,
            scrim = Color.Black.copy(alpha = SCRIM_ALPHA),
            isDark = false,
        )
    }
}
