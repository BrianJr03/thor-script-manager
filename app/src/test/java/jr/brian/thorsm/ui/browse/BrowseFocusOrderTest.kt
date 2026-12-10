package jr.brian.thorsm.ui.browse

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import jr.brian.thorsm.R
import jr.brian.thorsm.data.ReleasesState
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import jr.brian.thorsm.ui.versions.VersionsScreen
import jr.brian.thorsm.ui.versions.VersionsTags
import jr.brian.thorsm.ui.versions.VersionsUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * D-pad focus in Browse: the list (Refresh, every card and its notice), a script's page opened with A (its way back,
 * Make active, installed versions and releases), and back to the card the page was opened from.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class BrowseFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private val startAgain = ApplicationProvider.getApplicationContext<Context>().getString(R.string.action_start_again)

    private var nav by mutableStateOf(BrowseNav())

    private fun showBrowse() {
        kit.setContent {
            BrowseScreen(BrowseUiState(CARDS, nav), onIntent = ::reduce, onLeaveLeft = {}) { _, actions ->
                val snapshot = PreviewData.snapshot
                VersionsScreen(
                    VersionsUiState(snapshot, ReleasesState(RELEASES, loaded = true)),
                    ControlUiState(snapshot),
                    onIntent = {},
                    onControl = {},
                    onLeaveLeft = {},
                    pageActions = actions,
                )
            }
        }
    }

    /** The navigator's steps (see BrowseNavigator). */
    private fun reduce(intent: BrowseIntent) {
        nav = when (intent) {
            is BrowseIntent.Open -> BrowseNav(browsedId = intent.profileId, focusPage = intent.focusPage)
            is BrowseIntent.Close -> BrowseNav(returnTo = nav.browsedId, focusCard = intent.focusCard)
            BrowseIntent.FocusHandled -> nav.copy(focusPage = false, returnTo = null, focusCard = false)
            else -> nav
        }
    }

    @Test
    fun downVisitsRefreshThenEveryCardAndNotice() {
        showBrowse()
        kit.focusTag(BrowseTags.REFRESH)

        val expected = listOf(BrowseTags.REFRESH, BrowseTags.script(AYN), BrowseTags.script(SAVE), startAgain)
        assertEquals(expected, kit.walk(Key.DirectionDown))
    }

    @Test
    fun aOpensThePageOnTheWayBack() {
        showBrowse()
        kit.focusTag(BrowseTags.script(SAVE))

        kit.press(Key.ButtonA)

        assertEquals(BrowseTags.ALL_SCRIPTS, kit.focused())
        assertEquals(listOf(BrowseTags.ALL_SCRIPTS, BrowseTags.MAKE_ACTIVE), kit.walk(Key.DirectionRight).take(2))
    }

    @Test
    fun downOnThePageVisitsEveryVersionAndRelease() {
        showBrowse()
        kit.focusTag(BrowseTags.script(SAVE))
        kit.press(Key.ButtonA)

        val expected = listOf(BrowseTags.ALL_SCRIPTS) +
            PreviewData.versions.map { VersionsTags.installed(it.folderName) } +
            VersionsTags.REFRESH +
            RELEASES.map { VersionsTags.release(it.tag) }
        assertEquals(expected, kit.walk(Key.DirectionDown))
    }

    @Test
    fun allScriptsGoesBackToTheCardThePageWasOpenedFrom() {
        showBrowse()
        kit.focusTag(BrowseTags.script(SAVE))
        kit.press(Key.ButtonA)

        kit.press(Key.ButtonA)

        assertEquals(BrowseTags.script(SAVE), kit.focused())
    }

    private companion object {
        val AYN = AynRamScriptProfile.id
        val SAVE = SaveScriptProfile.id
        val CARDS = listOf(
            BrowseCard(AYN, "AynRamScript", "owner/ayn", active = true, loaded = true, installedTag = "8.5", latest = LatestRelease.None, updateAvailable = false, running = true),
            BrowseCard(
                SAVE, "SaveScript", "owner/save", active = false, loaded = true, installedTag = "v0.1.0", latest = LatestRelease.None,
                updateAvailable = false, running = false, stoppedUnexpectedly = true,
            ),
        )
        val RELEASES = listOf(
            Release("8.6", "8.6", Instant.parse("2026-12-01T10:00:00Z"), "Notes", prerelease = false, assets = emptyMap()),
            Release("8.5", "8.5", Instant.parse("2026-11-01T10:00:00Z"), "Notes", prerelease = false, assets = emptyMap()),
        )
    }
}
