package jr.brian.thorsm.ui.tools

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The emulators picker with a games choice on a narrow pane (a single screen with the control panel inline): each
 * emulator's name keeps real width and its Games button moves under the row instead of squeezing it (#151).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = NARROW_PANE)
class EmulatorsPickerNarrowTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)

    private val installed = PreviewData.emulators.filter { it.installed }

    private val games = GamesOverview(
        states = installed.associate { it.id to GamesState(it.id, PreviewGames.rows, noChoiceYet = true, listed = true) },
    )

    private val picker = EmulatorsPicker(
        folder = PreviewData.SAVESCRIPT_FOLDER,
        file = PreviewData.SAVESCRIPT_CONF,
        key = PreviewData.SAVESCRIPT_ENABLED,
        loading = false,
        emulators = PreviewData.emulators,
        selected = PreviewData.enabledEmulators,
        order = PreviewData.emulators.map { it.id },
    )

    @Test
    fun namesKeepTheirWidthAndGamesButtonsGoUnderTheRow() {
        kit.setContent { EmulatorsPickerPane(picker, onIntent = {}, onLeaveLeft = {}, games = games) }

        assertNamesHaveRoom()
    }

    @Test
    fun namesKeepTheirWidthAtTwiceTheFontSize() {
        kit.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = LARGE_FONT)) {
                EmulatorsPickerPane(picker, onIntent = {}, onLeaveLeft = {}, games = games)
            }
        }

        assertNamesHaveRoom()
    }

    @Test
    fun downGoesFromEachRowToItsGamesButtonThenTheNextRow() {
        kit.setContent { EmulatorsPickerPane(picker, onIntent = {}, onLeaveLeft = {}, games = games) }

        val expected = PreviewData.emulators.flatMap { listOf(ToolsTags.emulator(it.id), ToolsTags.emulatorGames(it.id)) }
        assertEquals(expected, kit.walk(Key.DirectionDown))
    }

    /**
     * Robolectric's stand-in font measures text far narrower than the real one, so this checks the room the name has
     * (from its start to the row's end) and where the button went, not the width of the text itself.
     */
    private fun assertNamesHaveRoom() {
        val minNameRoom = with(rule.density) { MIN_NAME_ROOM.toPx() }
        installed.forEach { emulator ->
            val name = rule.onNodeWithText(emulator.name, substring = true, useUnmergedTree = true).bounds()
            val row = rule.onNodeWithTag(ToolsTags.emulator(emulator.id)).bounds()
            val button = rule.onNodeWithTag(ToolsTags.emulatorGames(emulator.id)).bounds()
            assertTrue("${emulator.id}: the name has ${row.right - name.left}px", row.right - name.left >= minNameRoom)
            assertTrue("${emulator.id}: the Games button isn't under the row", button.top >= row.bottom)
        }
    }

    /** Its bounds in the pane, not clipped to the part scrolled into view. */
    private fun SemanticsNodeInteraction.bounds(): Rect {
        val node = fetchSemanticsNode()
        return Rect(node.positionInRoot, node.size.toSize())
    }

    private companion object {
        const val LARGE_FONT = 2f
        val MIN_NAME_ROOM = 160.dp
    }
}

/** About the width of the section pane on a single screen with the control panel inline. */
private const val NARROW_PANE = "w360dp-h720dp-port"
