package jr.brian.thorsm.ui.code

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.thorsm.data.code.CodeFocus
import jr.brian.thorsm.data.code.ShellExplainer
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-pad focus in Code: Right along the version and file chips, Down into the lines and through them, R2 jumping 20
 * lines, and Left to the rail from the first chip, any line and the explanation under the list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class CodeFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private var leftToRail = 0

    private fun showCode(lines: Int = LINES, inlineExplanation: Boolean = false) {
        val code = ShellExplainer().explain((1..lines).joinToString("\n") { "echo line $it" } + "\n")
        val state = CodeUiState(
            versions = VERSIONS,
            files = FILES,
            local = CodeLocal(VERSIONS.first(), FILES.first(), code),
            focused = CodeFocus(VERSIONS.first(), FILES.first(), code.last()),
        )
        kit.setContent {
            CodeScreen(state, onIntent = {}, inlineExplanation = inlineExplanation, onLeaveLeft = { leftToRail++ })
        }
    }

    @Test
    fun rightVisitsEveryVersionThenEveryFile() {
        showCode()
        kit.focusTag(CodeTags.version(VERSIONS.first()))

        assertEquals(VERSIONS.map(CodeTags::version) + FILES.map(CodeTags::file), kit.walk(Key.DirectionRight))
    }

    @Test
    fun downGoesIntoTheLinesOneAtATime() {
        showCode()
        kit.focusTag(CodeTags.version(VERSIONS.first()))

        val expected = listOf(CodeTags.version(VERSIONS.first())) + (1..STEPS).map(CodeTags::line)
        assertEquals(expected, kit.walk(Key.DirectionDown, maxSteps = STEPS))
    }

    @Test
    fun r2JumpsTwentyLines() {
        showCode()
        kit.focusTag(CodeTags.line(1))

        kit.press(Key.ButtonR2)

        assertEquals(CodeTags.line(1 + JUMP), kit.focused())
    }

    @Test
    fun leftGoesToTheRailFromTheFirstChipAndFromALine() {
        showCode()
        kit.focusTag(CodeTags.version(VERSIONS.first()))
        kit.press(Key.DirectionLeft)
        kit.focusTag(CodeTags.line(2))
        kit.press(Key.DirectionLeft)

        assertEquals(2, leftToRail)
    }

    @Test
    fun theExplanationUnderTheListIsReachedAfterTheLastLineAndLeftGoesToTheRail() {
        showCode(lines = SHORT, inlineExplanation = true)
        kit.focusTag(CodeTags.line(SHORT))

        kit.press(Key.DirectionDown)
        assertEquals(CodeTags.EXPLANATION, kit.focused())

        kit.press(Key.DirectionLeft)
        assertEquals(1, leftToRail)
    }

    private companion object {
        val VERSIONS = listOf("8.4-auto", "8.3-16gb")
        val FILES = listOf("dropcache.sh", "dropcache_body.sh")
        const val LINES = 40
        const val SHORT = 3
        const val STEPS = 5
        const val JUMP = 20
    }
}
