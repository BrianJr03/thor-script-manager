package jr.brian.thorsm.ui.versions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ReleasesState
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/** D-pad focus on a script's page while its releases load again and when its message goes away. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class VersionsFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)

    private var state by mutableStateOf(VersionsUiState())

    private fun showVersions(initial: VersionsUiState) {
        state = initial
        kit.setContent {
            VersionsScreen(state, ControlUiState(state.snapshot), onIntent = ::reduce, onControl = {}, onLeaveLeft = {})
        }
    }

    private fun reduce(intent: VersionsIntent) {
        if (intent == VersionsIntent.DismissMessage) state = state.copy(local = state.local.copy(message = null))
    }

    @Test
    fun refreshKeepsFocusWhileReleasesLoadThenDownReachesThem() {
        showVersions(LOADED)
        kit.focusTag(VersionsTags.REFRESH)

        state = state.copy(releases = ReleasesState(loading = true))
        rule.waitForIdle()
        assertEquals(VersionsTags.REFRESH, kit.focused())

        state = LOADED
        rule.waitForIdle()
        kit.press(Key.DirectionDown)
        assertEquals(VersionsTags.release(RELEASES.first().tag), kit.focused())
    }

    @Test
    fun refreshIsReachedDownFromTheLastVersionAndUpFromTheFirstRelease() {
        showVersions(LOADED)
        kit.focusTag(VersionsTags.installed(PreviewData.versions.last().folderName))

        kit.press(Key.DirectionDown)
        assertEquals(VersionsTags.REFRESH, kit.focused())

        kit.focusTag(VersionsTags.release(RELEASES.first().tag))
        kit.press(Key.DirectionUp)
        assertEquals(VersionsTags.REFRESH, kit.focused())
    }

    @Test
    fun dismissingTheMessageMovesFocusToTheFirstVersion() {
        showVersions(LOADED.copy(local = VersionsLocal(message = UiText.Raw("Deleted 8.2-16gb"))))
        kit.focusTag(VersionsTags.DISMISS_MESSAGE)

        kit.press(Key.ButtonA)

        assertEquals(VersionsTags.installed(PreviewData.versions.first().folderName), kit.focused())
    }

    private companion object {
        val RELEASES = listOf(Release("8.6", "8.6", Instant.parse("2026-12-01T10:00:00Z"), "Notes", prerelease = false, assets = emptyMap()))
        val LOADED = VersionsUiState(PreviewData.snapshot, ReleasesState(RELEASES, loaded = true))
    }
}
