package jr.brian.thorsm.ui.top

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.ProfileCapabilities

/**
 * The rail sections of the top screen. The declaration order is the rail order (A to Z, then Uninstall last); the rail,
 * L1/R1 and the tests all follow it, so a new section goes in its alphabetical place.
 */
enum class TopSection(val route: String, @param:StringRes val labelRes: Int, val icon: ImageVector) {
    ACTIVE("active", R.string.section_active, Icons.Filled.Memory),
    BROWSE("browse", R.string.section_browse, Icons.Filled.Explore),
    CODE("code", R.string.section_code, Icons.Filled.Code),
    PERFORMANCE("performance", R.string.section_performance, Icons.AutoMirrored.Filled.ShowChart),
    SETTINGS("settings", R.string.section_settings, Icons.Filled.Settings),
    TOOLS("tools", R.string.section_tools, Icons.Filled.Build),
    UNINSTALL("uninstall", R.string.section_uninstall, Icons.Filled.DeleteForever);

    /** Whether a profile with [capabilities] has anything to show in this section. */
    fun isSupported(capabilities: ProfileCapabilities): Boolean = when (this) {
        PERFORMANCE -> capabilities.performanceLog
        TOOLS -> capabilities.tools
        UNINSTALL -> capabilities.uninstall
        ACTIVE, BROWSE, CODE, SETTINGS -> true
    }

    companion object {
        /** The sections a profile with [capabilities] shows, in rail order. */
        fun visibleFor(capabilities: ProfileCapabilities): List<TopSection> = entries.filter { it.isSupported(capabilities) }
    }
}

/** The section before this one in [sections], wrapping around (L1). */
fun TopSection.previousIn(sections: List<TopSection>): TopSection = stepIn(sections, -1)

/** The section after this one in [sections], wrapping around (R1). */
fun TopSection.nextIn(sections: List<TopSection>): TopSection = stepIn(sections, 1)

private fun TopSection.stepIn(sections: List<TopSection>, step: Int): TopSection {
    if (sections.isEmpty()) return this
    val index = sections.indexOf(this)
    if (index < 0) return sections.first()
    return sections[(index + step + sections.size) % sections.size]
}

/**
 * What a tap or D-pad press on a rail item runs: [open] the section, unless it is the [shown] one already. [shown] is
 * read on every call, never kept. The rail holds on to the first handler it gets, since Compose sees later ones as
 * equal (references to a local function compare equal whatever values they captured), so a handler that kept the
 * section shown when it was made ignored taps on that section once another one was open.
 */
class SectionSelect(private val shown: () -> TopSection, private val open: (TopSection) -> Unit) {
    fun select(section: TopSection) {
        if (section != shown()) open(section)
    }
}
