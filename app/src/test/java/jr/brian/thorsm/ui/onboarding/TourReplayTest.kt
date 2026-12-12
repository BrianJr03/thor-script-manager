package jr.brian.thorsm.ui.onboarding

import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.settings.AppSettings
import jr.brian.thorsm.data.update.AppUpdateState
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.settings.SettingsScreen
import jr.brian.thorsm.ui.settings.SettingsTags
import jr.brian.thorsm.ui.settings.SettingsUiState
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Replay tour in Settings: A on it starts the tour from its first step, the gamepad walks every step, and after Done
 * focus is back on Replay tour.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class TourReplayTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private val intents = mutableListOf<TourIntent>()
    private var state by mutableStateOf(TourUiState(gate = TourGate(storageReady = true), seen = true))

    @Before
    fun reduceMotion() {
        // The spotlight's pulse is an endless animation; with reduced motion it stays still and the test can idle.
        setAnimatorScale(0f)
    }

    @After
    fun restoreMotion() {
        setAnimatorScale(1f)
    }

    /** The view model's step math, so the test drives the real host and screen without a store. */
    private fun onIntent(intent: TourIntent) {
        intents += intent
        val step = state.stepIndex
        state = when (intent) {
            TourIntent.Start -> if (step == null) state.copy(stepIndex = 0) else state
            TourIntent.Next -> state.copy(stepIndex = step?.let { tourNextStep(it, state.steps.size) })
            TourIntent.Back -> state.copy(stepIndex = step?.let(::tourBackStep))
            TourIntent.Skip, TourIntent.Finish -> state.copy(stepIndex = null)
            is TourIntent.GateChanged -> state.copy(gate = intent.gate)
            is TourIntent.ScriptChanged -> state.copy(steps = tourSteps(intent.deviceReport))
        }
    }

    private fun showSettings() {
        val snapshot = ScriptSnapshot(loaded = true, storageGranted = true, rootAvailable = true, profile = AynRamScriptProfile)
        kit.setContent {
            TourHost(state, ::onIntent) {
                SettingsScreen(
                    state = SettingsUiState(settings = AppSettings(), snapshot = snapshot, installRoot = INSTALL_ROOT),
                    onIntent = {},
                    onOpenAllFilesSettings = {},
                    hasSecondDisplay = true,
                    updateState = AppUpdateState(),
                    canInstallUpdates = true,
                    onUpdateIntent = {},
                    onLeaveLeft = {},
                    onReplayTour = { onIntent(TourIntent.Start) },
                )
            }
        }
    }

    private fun focusReplay() {
        rule.onNodeWithTag(SettingsTags.REPLAY_TOUR).performScrollTo()
        kit.focusTag(SettingsTags.REPLAY_TOUR)
    }

    @Test
    fun replayStartsTheTourFromItsFirstStep() {
        showSettings()
        focusReplay()

        kit.press(Key.ButtonA)
        assertEquals(listOf<TourIntent>(TourIntent.Start), intents)
        assertEquals(0, state.stepIndex)
        rule.onNodeWithTag(TourTags.CALLOUT).assertIsDisplayed()
    }

    @Test
    fun afterDoneFocusIsBackOnReplay() {
        showSettings()
        focusReplay()
        kit.press(Key.ButtonA)

        repeat(state.steps.size - 1) { kit.press(Key.ButtonA) }
        assertEquals(state.steps.lastIndex, state.stepIndex)
        kit.press(Key.ButtonA)

        assertFalse(state.running)
        assertEquals(SettingsTags.REPLAY_TOUR, kit.focused())
        // One press of A per step and the Start: the tour never moved focus or ran Replay again.
        assertEquals(1 + state.steps.size, intents.size)
        assertTrue(intents.drop(1).all { it == TourIntent.Next })
    }

    @Test
    fun aSkippedReplayAlsoLeavesFocusOnReplay() {
        showSettings()
        focusReplay()
        kit.press(Key.ButtonA)
        kit.press(Key.ButtonA)
        kit.press(Key.ButtonY)

        assertFalse(state.running)
        assertEquals(SettingsTags.REPLAY_TOUR, kit.focused())
    }

    private fun setAnimatorScale(scale: Float) {
        Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
    }

    private companion object {
        const val INSTALL_ROOT = "/storage/emulated/0/Download/AynRamScript"
    }
}
