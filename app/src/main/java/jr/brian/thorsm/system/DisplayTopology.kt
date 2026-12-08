package jr.brian.thorsm.system

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display

/**
 * Resolves the Thor's two displays (from Command Panel). Top is always `Display.DEFAULT_DISPLAY` (0); the bottom is
 * the first display with a non-zero id (4 on the Thor). On a single-screen device [bottomDisplay] is null.
 */
class DisplayTopology(context: Context) {
    private val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    val topDisplay: Display? get() = dm.getDisplay(Display.DEFAULT_DISPLAY)
    val bottomDisplay: Display? get() = dm.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
}
