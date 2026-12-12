package jr.brian.thorsm.ui.top

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.focus.FocusedBounds
import jr.brian.thorsm.ui.focus.LocalFocusKeys
import jr.brian.thorsm.ui.focus.LocalFocusedBounds
import jr.brian.thorsm.ui.focus.LocalInContentPane
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.theme.ThorSmTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Where focus lands in the content when sections change: L1/R1 and A on the rail go into the section's content, on the
 * control last used there, else its first control, never passing through the script switcher on the way. The host
 * below wires the real [Rail], [SectionFocus] and controls the way TopScreen does, with stand-in sections (TopScreen
 * itself needs the app's view models).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class SectionFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)

    @Test
    fun r1AndL1LandOnTheNextSectionsFirstControl() {
        kit.setContent { SectionsHost() }
        kit.focusTag(FakeTags.button(TopSection.ACTIVE, 2))

        kit.press(Key.ButtonR1)
        assertEquals(FakeTags.button(TopSection.BROWSE, 0), kit.focused())

        kit.press(Key.ButtonL1)
        kit.press(Key.ButtonL1)
        assertEquals(FakeTags.button(TopSection.UNINSTALL, 0), kit.focused())
    }

    @Test
    fun l1AndR1NeverHandFocusToTheSwitcherOnTheWay() {
        val switcherFocused = mutableListOf<Boolean>()
        kit.setContent { SectionsHost(onSwitcherFocused = { switcherFocused += it }) }
        kit.focusTag(FakeTags.button(TopSection.ACTIVE, 2))
        switcherFocused.clear()

        repeat(TopSection.entries.size) { kit.press(Key.ButtonR1) }
        kit.press(Key.ButtonL1)
        assertEquals(FakeTags.button(TopSection.UNINSTALL, 0), kit.focused())
        assertTrue("the switcher took focus during a section change", switcherFocused.none { it })
    }

    @Test
    fun rightFromTheRailReturnsToTheControlLastUsed() {
        kit.setContent { SectionsHost() }
        kit.focusTag(FakeTags.button(TopSection.ACTIVE, 2))
        kit.focusTag(RailTags.item(TopSection.ACTIVE))

        kit.press(Key.DirectionRight)
        assertEquals(FakeTags.button(TopSection.ACTIVE, 2), kit.focused())
    }

    @Test
    fun aOnTheRailOpensTheSectionWithFocusInItsContent() {
        kit.setContent { SectionsHost() }
        kit.focusTag(RailTags.item(TopSection.ACTIVE))
        kit.press(Key.DirectionDown)
        kit.press(Key.DirectionDown)

        kit.press(Key.ButtonA)
        assertEquals(FakeTags.button(TopSection.CODE, 0), kit.focused())
    }

    @Test
    fun goingBackToASectionLandsOnTheControlLastUsedThere() {
        kit.setContent { SectionsHost() }
        kit.focusTag(FakeTags.button(TopSection.ACTIVE, 2))

        kit.press(Key.ButtonR1)
        kit.focusTag(FakeTags.button(TopSection.BROWSE, 1))
        kit.press(Key.ButtonL1)
        assertEquals(FakeTags.button(TopSection.ACTIVE, 2), kit.focused())

        // From the rail: A on Browse comes back to its second control.
        kit.focusTag(RailTags.item(TopSection.BROWSE))
        kit.press(Key.ButtonA)
        assertEquals(FakeTags.button(TopSection.BROWSE, 1), kit.focused())
    }
}

/** TopScreen's rail, pane and L1/R1 wiring around stand-in sections, each composed only while shown. */
@Composable
private fun SectionsHost(onSwitcherFocused: (Boolean) -> Unit = {}) {
    val sections = TopSection.entries
    val tracker = remember { FocusedBounds() }
    val focus = remember { SectionFocus(tracker) }
    val railFocus = remember { sections.associateWith { FocusRequester() } }
    val holder = rememberSaveableStateHolder()
    var current by remember { mutableStateOf(sections.first()) }
    var enterSoon by remember { mutableIntStateOf(0) }
    var paneHasFocus by remember { mutableStateOf(false) }
    SideEffect { focus.show(current) }

    fun select(section: TopSection) {
        focus.show(section)
        current = section
    }
    fun openAndEnter(section: TopSection) {
        if (paneHasFocus && section != current) focus.hold()
        select(section)
        enterSoon++
    }
    LaunchedEffect(enterSoon) {
        if (enterSoon > 0) {
            withFrameNanos { }
            focus.enter()
        }
    }

    CompositionLocalProvider(LocalFocusedBounds provides tracker, LocalFocusKeys provides focus.keys) {
        Row(
            Modifier.onPreviewKeyEvent { e ->
                val target = when (e.key) {
                    Key.ButtonL1 -> current.previousIn(sections)
                    Key.ButtonR1 -> current.nextIn(sections)
                    else -> return@onPreviewKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) openAndEnter(target)
                true
            },
        ) {
            Rail(
                current, sections, railFocus, onSelect = ::select, onRight = { focus.enter() }, onOpen = ::openAndEnter,
                switcher = { pillModifier -> FakeSwitcher(onSwitcherFocused, pillModifier) },
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onFocusChanged { paneHasFocus = it.hasFocus }
                    .sectionFocusPane(focus),
            ) {
                CompositionLocalProvider(LocalInContentPane provides true) {
                    holder.SaveableStateProvider(current.route) { FakeSection(current) }
                }
            }
        }
    }
}

/** A focusable stand-in for the script switcher pill, at the top of the rail like the real one. */
@Composable
private fun FakeSwitcher(onFocused: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(ThorSmTheme.spacing.touchTarget)
            .testTag(FakeTags.SWITCHER)
            .onFocusChanged { onFocused(it.isFocused) }
            .focusControl(focusState()) {},
    )
}

@Composable
private fun FakeSection(section: TopSection) {
    Column {
        repeat(FakeTags.BUTTONS) { index ->
            Box(
                Modifier
                    .size(ThorSmTheme.spacing.touchTarget)
                    .testTag(FakeTags.button(section, index))
                    .focusControl(focusState()) {},
            )
        }
    }
}

/** Tags for the stand-in sections' controls, `section.kind.id`. */
private object FakeTags {
    const val BUTTONS = 3
    const val SWITCHER = "top.button.fake_switcher"

    fun button(section: TopSection, index: Int): String = "${section.route}.button.fake_$index"
}
