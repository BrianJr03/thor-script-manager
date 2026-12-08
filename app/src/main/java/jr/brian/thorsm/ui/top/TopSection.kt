package jr.brian.thorsm.ui.top

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import jr.brian.thorsm.R

/** The rail sections of the top screen in rail order: A to Z, then Uninstall last (L1/R1 step through them in this order). */
enum class TopSection(val route: String, @param:StringRes val labelRes: Int, val icon: ImageVector) {
    ACTIVE("active", R.string.section_active, Icons.Filled.Memory),
    CODE("code", R.string.section_code, Icons.Filled.Code),
    PERFORMANCE("performance", R.string.section_performance, Icons.AutoMirrored.Filled.ShowChart),
    SETTINGS("settings", R.string.section_settings, Icons.Filled.Settings),
    TOOLS("tools", R.string.section_tools, Icons.Filled.Build),
    VERSIONS("versions", R.string.section_versions, Icons.Filled.Download),
    UNINSTALL("uninstall", R.string.section_uninstall, Icons.Filled.DeleteForever);

    fun previous(): TopSection = entries[(ordinal - 1 + entries.size) % entries.size]
    fun next(): TopSection = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromRoute(route: String?): TopSection? = entries.firstOrNull { it.route == route }
    }
}
