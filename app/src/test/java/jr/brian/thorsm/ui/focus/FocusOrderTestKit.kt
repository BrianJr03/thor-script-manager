package jr.brian.thorsm.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Drives D-pad focus in a Robolectric Compose test and reads back where it went.
 *
 * Controls are named by their test tag, `section.kind.id` (`settings.chip.live_poll_5`, `settings.button.refresh`;
 * see SettingsTags), set at the call site through the control's `modifier`. A focused node without a tag is named by
 * its text (rail items, cards), so a test can still follow focus through untagged UI.
 *
 * Use it from a test running under `RobolectricTestRunner` with a `createComposeRule()`.
 */
class FocusOrderTestKit(private val rule: ComposeContentTestRule) {

    /** Shows [content] in the app theme, on the background color, like the activities do. */
    fun setContent(content: @Composable () -> Unit) {
        rule.setContent {
            ThorSmTheme {
                Box(Modifier.fillMaxSize().background(ThorSmTheme.colors.bg)) { content() }
            }
        }
        rule.waitForIdle()
    }

    /** Gives focus to the control tagged [tag]. */
    fun focusTag(tag: String) = focus(rule.onNodeWithTag(tag))

    /** Gives focus to the control showing [text] (for untagged controls such as rail items). */
    fun focusText(text: String) = focus(rule.onNodeWithText(text))

    /** The focused control's name (tag, else text), or null when nothing has focus. */
    fun focused(): String? {
        val nodes = rule.onAllNodes(isFocused()).fetchSemanticsNodes()
        check(nodes.size <= 1) { "more than one focused node: ${nodes.map(::nameOf)}" }
        return nodes.firstOrNull()?.let(::nameOf)
    }

    /** Presses [key] once, as the D-pad would: key down then key up, sent to whatever has focus. */
    @OptIn(ExperimentalTestApi::class)
    fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    /**
     * Presses [key] until focus stops moving (or comes back to a control already visited), and returns every
     * control focus was on, starting with the current one. Gives up after [maxSteps] presses.
     */
    fun walk(key: Key, maxSteps: Int = MAX_STEPS): List<String?> {
        val visited = mutableListOf(focused())
        repeat(maxSteps) {
            press(key)
            val now = focused()
            if (now == visited.last() || now in visited) return visited
            visited += now
        }
        return visited
    }

    private fun focus(node: SemanticsNodeInteraction) {
        node.requestFocus()
        rule.waitForIdle()
    }

    private fun nameOf(node: SemanticsNode): String =
        node.config.getOrNull(SemanticsProperties.TestTag) ?: textOf(node).ifEmpty { NO_NAME }

    /** The node's text, else its content description, else its children's (a card that doesn't merge its text). */
    private fun textOf(node: SemanticsNode): String {
        val config = node.config
        val own = config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ")
            .ifEmpty { config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ") }
        return own.ifEmpty { node.children.map(::textOf).filter { it.isNotEmpty() }.joinToString(" ") }
    }

    private companion object {
        const val MAX_STEPS = 50
        const val NO_NAME = "(untagged, no text)"
    }
}
