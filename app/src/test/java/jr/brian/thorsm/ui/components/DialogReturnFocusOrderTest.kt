package jr.brian.thorsm.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.focus.FocusedBounds
import jr.brian.thorsm.ui.focus.LocalFocusedBounds
import jr.brian.thorsm.ui.focus.LocalInContentPane
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A dialog hosted beside the top screen, not inside it (the update dialog and the trust prompt, in MainActivity), gives
 * focus back to the control that had it when the dialog appeared, through the activity's shared tracker. The dialog's
 * own buttons never become the control the pane remembers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class DialogReturnFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private val tracker = FocusedBounds()
    private var dialogOpen by mutableStateOf(false)

    @Test
    fun cancelReturnsFocusToTheControlThatOpenedTheDialog() {
        kit.setContent { ActivityHost() }
        kit.focusTag(Tags.button(OPENER))

        kit.press(Key.ButtonA)
        assertDialogFocused()

        rule.onNodeWithText(CANCEL).performClick()
        rule.waitForIdle()
        assertEquals(Tags.button(OPENER), kit.focused())
    }

    @Test
    fun aDialogThatAppearsByItselfReturnsFocusWhereItWas() {
        // A command from the bottom screen raises the trust prompt while the top screen sits on another control.
        kit.setContent { ActivityHost() }
        kit.focusTag(Tags.button(OTHER))

        dialogOpen = true
        rule.waitForIdle()
        assertDialogFocused()

        // Answered on the other screen: the dialog closes without a press here.
        dialogOpen = false
        rule.waitForIdle()
        assertEquals(Tags.button(OTHER), kit.focused())
    }

    @Test
    fun theDialogsButtonsAreNotRemembered() {
        kit.setContent { ActivityHost() }
        kit.focusTag(Tags.button(OPENER))
        val remembered = tracker.lastInPane
        assertNotNull(remembered)

        kit.press(Key.ButtonA)
        assertDialogFocused()
        pressInDialog(Key.DirectionRight)
        rule.onNodeWithText(CONFIRM).assertIsFocused()
        assertSame(remembered, tracker.lastInPane)
    }

    // The dialog is its own window: under Robolectric each window keeps its own focused node, so ask the dialog's.
    private fun assertDialogFocused() {
        rule.onNodeWithText(CANCEL).assertIsFocused()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun pressInDialog(key: Key) {
        rule.onNode(isFocused() and hasAnyAncestor(isDialog())).performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    /** MainActivity's shape: one tracker above a stand-in pane and the dialog, which sits outside the pane. */
    @Composable
    private fun ActivityHost() {
        CompositionLocalProvider(LocalFocusedBounds provides tracker) {
            Box {
                CompositionLocalProvider(LocalInContentPane provides true) {
                    Column {
                        PaneButton(OPENER) { dialogOpen = true }
                        PaneButton(OTHER) {}
                    }
                }
            }
            if (dialogOpen) {
                ThorDialog(
                    title = TITLE,
                    confirm = DialogAction(CONFIRM, { dialogOpen = false }),
                    onDismiss = { dialogOpen = false },
                    dismiss = DialogAction(CANCEL, { dialogOpen = false }),
                    focusDismiss = true,
                ) {}
            }
        }
    }

    @Composable
    private fun PaneButton(id: String, onActivate: () -> Unit) {
        Box(
            Modifier
                .size(ThorSmTheme.spacing.touchTarget)
                .testTag(Tags.button(id))
                .focusControl(focusState(), onActivate),
        )
    }

    /** Tags for the stand-in pane's controls, `section.kind.id`. */
    private object Tags {
        fun button(id: String): String = "active.button.$id"
    }

    private companion object {
        const val OPENER = "start_plus"
        const val OTHER = "other"
        const val TITLE = "Trust these files?"
        const val CONFIRM = "Trust"
        const val CANCEL = "Cancel"
    }
}
