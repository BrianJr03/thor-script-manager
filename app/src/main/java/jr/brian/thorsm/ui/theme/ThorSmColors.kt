package jr.brian.thorsm.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Color tokens. [Dark] is Command Panel's companion style (its CompanionPalette.Default on the stock TccColors); [ram]
 * is TccColors' RAM ring green, the accent for memory charts.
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
    /** File cache series. */
    val cache: Color,
    /** PSI series. */
    val pressure: Color,
    /** Free outside Movable series. */
    val normalFree: Color,
    /** Drop markers. */
    val drop: Color,
    /** Plus online / restore markers. */
    val plus: Color,
    val focusRing: Color,
    val isDark: Boolean,
) {
    companion object {
        private val RamGreen = Color(0xFF76CA40)

        val Dark = ThorSmColors(
            bg = Color(0xFF0D0E12),
            rail = Color(0xFF0A0B0E),
            surface = Color(0xFF16181F),
            surfaceHigh = Color(0xFF20232C),
            border = Color(0xFF262A34),
            accent = Color(0xFF7C6FFF),
            accentSoft = Color(0x1F7C6FFF),
            accentFocused = Color(0xFF9488FF),
            onAccent = Color.White,
            textPrimary = Color(0xFFF1F2F6),
            textSecondary = Color(0xFF9AA1B2),
            textTertiary = Color(0xFF666D7E),
            danger = Color(0xFFF26069),
            success = Color(0xFF53D483),
            warning = Color(0xFFE2A93B),
            ram = RamGreen,
            ramSoft = Color(0x3376CA40),
            cache = Color(0xFF70E7FF),
            pressure = Color(0xFFEE188C),
            normalFree = Color(0xFFE26E01),
            drop = Color(0xFFF6A6A6),
            plus = Color(0xFFB8A9FF),
            focusRing = Color(0xFFF1F2F6),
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
            cache = Color(0xFF0A8FB0),
            pressure = Color(0xFFC2106F),
            normalFree = Color(0xFFB45500),
            drop = Color(0xFFC9303A),
            plus = Color(0xFF5B4FE0),
            focusRing = Color(0xFF1A1B20),
            isDark = false,
        )
    }
}
