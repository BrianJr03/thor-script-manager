package jr.brian.thorsm.ui.onboarding

import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * While the tour shows it traps the gamepad: the D-pad moves nothing underneath, A / R1 go to the next step, B / L1 back,
 * Y skips, and each press does one thing. When it ends, focus is still on the control that had it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class TourFocusTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private val intents = mutableListOf<TourIntent>()
    private var state by mutableStateOf(TourUiState(gate = TourGate(storageReady = true)))

    @Before
    fun reduceMotion() {
        // The spotlight's pulse is an endless animation; with reduced motion it stays still and the test can idle.
        setAnimatorScale(0f)
    }

    @After
    fun restoreMotion() {
        setAnimatorScale(1f)
    }

    private fun show() {
        kit.setContent {
            TourHost(state, onIntent = { intents += it }) {
                Column {
                    ThorButton("One", {}, Modifier.testTag(ONE))
                    ThorButton("Two", {}, Modifier.testTag(TWO))
                }
            }
        }
    }

    private fun startTour(step: Int = 0) {
        state = state.copy(stepIndex = step)
        rule.waitForIdle()
    }

    @Test
    fun theDpadMovesNothingWhileTheTourShows() {
        show()
        kit.focusTag(TWO)
        startTour()
        rule.onNodeWithTag(TourTags.CALLOUT).assertIsDisplayed()

        kit.press(Key.DirectionUp)
        kit.press(Key.DirectionDown)
        kit.press(Key.ButtonStart)
        kit.press(Key.ButtonX)
        assertEquals(TWO, kit.focused())
        assertEquals(emptyList<TourIntent>(), intents)
    }

    @Test
    fun eachPressDoesOneThing() {
        show()
        kit.focusTag(TWO)
        startTour(step = 1)

        kit.press(Key.ButtonA)
        kit.press(Key.ButtonR1)
        kit.press(Key.DirectionRight)
        kit.press(Key.ButtonB)
        kit.press(Key.ButtonL1)
        kit.press(Key.DirectionLeft)
        kit.press(Key.Back)
        kit.press(Key.ButtonY)
        assertEquals(
            List(3) { TourIntent.Next } + List(4) { TourIntent.Back } + TourIntent.Skip,
            intents,
        )
    }

    @Test
    fun focusIsWhereItWasWhenTheTourEnds() {
        show()
        kit.focusTag(TWO)
        startTour()
        kit.press(Key.ButtonY)

        state = state.copy(stepIndex = null)
        rule.waitForIdle()
        assertEquals(TWO, kit.focused())
        kit.press(Key.DirectionUp)
        assertEquals(ONE, kit.focused())
    }

    @Test
    fun aPausedTourLetsKeysThrough() {
        show()
        kit.focusTag(TWO)
        startTour()
        state = state.copy(gate = state.gate.copy(updateDialogUp = true))
        rule.waitForIdle()

        kit.press(Key.DirectionUp)
        kit.press(Key.ButtonA)
        assertEquals(ONE, kit.focused())
        assertEquals(emptyList<TourIntent>(), intents)
    }

    @Test
    fun withNothingFocusedTheTourTakesFocusAndStillWorks() {
        show()
        startTour()

        assertEquals(TourTags.LAYER, kit.focused())
        kit.press(Key.ButtonA)
        kit.press(Key.ButtonY)
        assertEquals(listOf(TourIntent.Next, TourIntent.Skip), intents)
    }

    private fun setAnimatorScale(scale: Float) {
        Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
    }

    private companion object {
        const val ONE = "test.button.one"
        const val TWO = "test.button.two"
    }
}
