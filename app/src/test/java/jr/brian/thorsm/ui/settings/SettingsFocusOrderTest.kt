package jr.brian.thorsm.ui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.settings.AppSettings
import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.data.update.AppUpdateState
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-pad focus order on Settings (AynRamScript, root and storage granted, a second display). Down goes card by card,
 * landing on each card's first control; Right goes along a card's row of chips.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class SettingsFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)

    private fun showSettings() {
        val snapshot = ScriptSnapshot(loaded = true, storageGranted = true, rootAvailable = true, profile = AynRamScriptProfile)
        kit.setContent {
            SettingsScreen(
                state = SettingsUiState(settings = AppSettings(), snapshot = snapshot, installRoot = INSTALL_ROOT),
                onIntent = {},
                onOpenAllFilesSettings = {},
                hasSecondDisplay = true,
                updateState = AppUpdateState(),
                canInstallUpdates = true,
                onUpdateIntent = {},
                onLeaveLeft = {},
            )
        }
    }

    @Test
    fun everyControlIsTagged() {
        showSettings()
        val tags = DefaultPackage.entries.map(SettingsTags::defaultPackage) +
            AppSettings.LIVE_POLL_CHOICES.map(SettingsTags::livePoll) +
            listOf(true, false).flatMap { listOf(SettingsTags.secondDisplay(it), SettingsTags.releaseAlerts(it), SettingsTags.restartIfStopped(it)) } +
            listOf(SettingsTags.REFRESH, SettingsTags.CHECK_FOR_UPDATES)
        tags.forEach { rule.onNodeWithTag(it).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun rightVisitsEveryLivePollChip() {
        showSettings()
        val chips = AppSettings.LIVE_POLL_CHOICES.map(SettingsTags::livePoll)
        kit.focusTag(chips.first())

        assertEquals(chips, kit.walk(Key.DirectionRight))
    }

    @Ignore("Fails until #83 lands: Down skips the cards and jumps to Check for updates")
    @Test
    fun downVisitsEveryCardThenCheckForUpdatesLast() {
        showSettings()
        val expected = listOf(
            SettingsTags.defaultPackage(DefaultPackage.entries.first()),
            SettingsTags.livePoll(AppSettings.LIVE_POLL_CHOICES.first()),
            SettingsTags.secondDisplay(true),
            SettingsTags.releaseAlerts(true),
            SettingsTags.restartIfStopped(true),
            SettingsTags.REFRESH,
            SettingsTags.CHECK_FOR_UPDATES,
        )
        kit.focusTag(expected.first())

        assertEquals(expected, kit.walk(Key.DirectionDown))
    }

    private companion object {
        const val INSTALL_ROOT = "/storage/emulated/0/Download/AynRamScript"
    }
}
