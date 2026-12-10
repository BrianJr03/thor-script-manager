package jr.brian.thorsm.ui.top

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** D-pad Up/Down on the rail visits every section in rail order (A to Z, Uninstall last) and opens each one. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class RailFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private val labels = TopSection.entries.map { RuntimeEnvironment.getApplication().getString(it.labelRes) }
    private var opened = TopSection.entries.first()

    private fun showRail() {
        kit.setContent {
            var current by remember { mutableStateOf(TopSection.entries.first()) }
            val requesters = remember { TopSection.entries.associateWith { FocusRequester() } }
            Rail(current, TopSection.entries, requesters, onSelect = { current = it; opened = it }, onRight = {})
        }
    }

    @Test
    fun downVisitsEverySectionInOrder() {
        showRail()
        kit.focusText(labels.first())

        assertEquals(labels, kit.walk(Key.DirectionDown))
        assertEquals(TopSection.entries.last(), opened)
    }

    @Test
    fun upVisitsEverySectionInReverse() {
        showRail()
        kit.focusText(labels.last())

        assertEquals(labels.reversed(), kit.walk(Key.DirectionUp))
        assertEquals(TopSection.entries.first(), opened)
    }
}

/** The AYN Thor's top screen, landscape. */
internal const val TOP_SCREEN = "w1280dp-h720dp-land"
