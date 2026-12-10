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
import org.robolectric.annotation.Config

/**
 * D-pad Up/Down on the rail visits every section in rail order (A to Z, Uninstall last) without opening any of them;
 * A opens the focused one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class RailFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private val tags = TopSection.entries.map(RailTags::item)
    private val opened = mutableListOf<TopSection>()

    private fun showRail() {
        kit.setContent {
            var current by remember { mutableStateOf(TopSection.entries.first()) }
            val requesters = remember { TopSection.entries.associateWith { FocusRequester() } }
            Rail(current, TopSection.entries, requesters, onSelect = { current = it; opened += it }, onRight = {})
        }
    }

    @Test
    fun downVisitsEverySectionInOrderAndOpensNone() {
        showRail()
        kit.focusTag(tags.first())

        assertEquals(tags, kit.walk(Key.DirectionDown))
        assertEquals(emptyList<TopSection>(), opened)
    }

    @Test
    fun upVisitsEverySectionInReverseAndOpensNone() {
        showRail()
        kit.focusTag(tags.last())

        assertEquals(tags.reversed(), kit.walk(Key.DirectionUp))
        assertEquals(emptyList<TopSection>(), opened)
    }

    @Test
    fun aOpensTheFocusedSection() {
        showRail()
        kit.focusTag(RailTags.item(TopSection.ACTIVE))
        kit.press(Key.DirectionDown)
        kit.press(Key.DirectionDown)

        kit.press(Key.ButtonA)
        assertEquals(listOf(TopSection.CODE), opened)
    }
}

/** The AYN Thor's top screen, landscape. */
internal const val TOP_SCREEN = "w1280dp-h720dp-land"
