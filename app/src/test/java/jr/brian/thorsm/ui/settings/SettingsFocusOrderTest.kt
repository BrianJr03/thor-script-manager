package jr.brian.thorsm.ui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.conf.ConfKeyValue
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.settings.AppSettings
import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.data.settings.StartMode
import jr.brian.thorsm.data.update.AppUpdateState
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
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

    private fun showSettings(profile: ScriptProfile = AynRamScriptProfile, options: ScriptOptions = ScriptOptions()) {
        val snapshot = ScriptSnapshot(loaded = true, storageGranted = true, rootAvailable = true, profile = profile)
        kit.setContent {
            SettingsScreen(
                state = SettingsUiState(settings = AppSettings(), snapshot = snapshot, installRoot = INSTALL_ROOT, options = options),
                onIntent = {},
                onOpenAllFilesSettings = {},
                hasSecondDisplay = true,
                updateState = AppUpdateState(),
                canInstallUpdates = true,
                onUpdateIntent = {},
                onLeaveLeft = {},
                onReplayTour = {},
            )
        }
    }

    @Test
    fun everyControlIsTagged() {
        showSettings()
        val tags = DefaultPackage.entries.map(SettingsTags::defaultPackage) +
            StartMode.entries.map(SettingsTags::startMode) +
            AppSettings.LIVE_POLL_CHOICES.map(SettingsTags::livePoll) +
            listOf(true, false).flatMap { listOf(SettingsTags.secondDisplay(it), SettingsTags.releaseAlerts(it), SettingsTags.restartIfStopped(it)) } +
            listOf(SettingsTags.REFRESH, SettingsTags.CHECK_FOR_UPDATES, SettingsTags.REPLAY_TOUR)
        tags.forEach { rule.onNodeWithTag(it).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun rightVisitsEveryLivePollChip() {
        showSettings()
        val chips = AppSettings.LIVE_POLL_CHOICES.map(SettingsTags::livePoll)
        kit.focusTag(chips.first())

        assertEquals(chips, kit.walk(Key.DirectionRight))
    }

    @Test
    fun downVisitsEveryCardThenReplayTourLast() {
        showSettings()
        val expected = listOf(
            SettingsTags.defaultPackage(DefaultPackage.entries.first()),
            SettingsTags.startMode(StartMode.PLUS),
            SettingsTags.livePoll(AppSettings.LIVE_POLL_CHOICES.first()),
            SettingsTags.secondDisplay(true),
            SettingsTags.releaseAlerts(true),
            SettingsTags.restartIfStopped(true),
            SettingsTags.REFRESH,
            SettingsTags.CHECK_FOR_UPDATES,
            SettingsTags.REPLAY_TOUR,
        )
        kit.focusTag(expected.first())

        assertEquals(expected, kit.walk(Key.DirectionDown))
    }

    @Test
    fun rightGoesFromPlusToBasic() {
        showSettings()
        val chips = listOf(StartMode.PLUS, StartMode.BASIC).map(SettingsTags::startMode)
        kit.focusTag(chips.first())

        assertEquals(chips, kit.walk(Key.DirectionRight))
    }

    @Test
    fun startWithoutMenuCardComesAfterStartModeWhenAVersionCanSkipIt() {
        showSettings(options = ScriptOptions(skipMenu = true))
        val expected = listOf(
            SettingsTags.startMode(StartMode.PLUS),
            SettingsTags.startWithoutMenu(true),
            SettingsTags.livePoll(AppSettings.LIVE_POLL_CHOICES.first()),
        )
        kit.focusTag(expected.first())

        assertEquals(expected, kit.walk(Key.DirectionDown).take(expected.size))
    }

    @Test
    fun rightGoesFromStartWithoutMenuOnToOff() {
        showSettings(options = ScriptOptions(skipMenu = true))
        val chips = listOf(true, false).map(SettingsTags::startWithoutMenu)
        kit.focusTag(chips.first())

        assertEquals(chips, kit.walk(Key.DirectionRight))
    }

    @Test
    fun notificationCardComesAfterStartWithoutMenu() {
        showSettings(options = ScriptOptions(skipMenu = true, notification = NotificationOption("8.8-auto", on = true)))
        val expected = listOf(
            SettingsTags.startMode(StartMode.PLUS),
            SettingsTags.startWithoutMenu(true),
            SettingsTags.notification(true),
            SettingsTags.livePoll(AppSettings.LIVE_POLL_CHOICES.first()),
        )
        kit.focusTag(expected.first())

        assertEquals(expected, kit.walk(Key.DirectionDown).take(expected.size))
    }

    @Test
    fun rightGoesFromNotificationOnToOff() {
        showSettings(options = ScriptOptions(notification = NotificationOption("8.8-auto", on = false)))
        val chips = listOf(true, false).map(SettingsTags::notification)
        kit.focusTag(chips.first())

        assertEquals(chips, kit.walk(Key.DirectionRight))
    }

    @Test
    fun noNotificationSettingMeansNoCard() {
        showSettings()

        listOf(true, false).forEach { rule.onNodeWithTag(SettingsTags.notification(it)).assertDoesNotExist() }
    }

    @Test
    fun pcBackupCardGoesSizesThenSteamCloudThenLivePoll() {
        showSettings(SaveScriptProfile, ScriptOptions(pcBackup = pcBackup))
        val expected = listOf(
            SettingsTags.pcSizeMb(pcBackup.sizeChoicesMb.first()),
            SettingsTags.pcSteamCloud(true),
            SettingsTags.livePoll(AppSettings.LIVE_POLL_CHOICES.first()),
        )
        kit.focusTag(expected.first())

        assertEquals(expected, kit.walk(Key.DirectionDown).take(expected.size))
    }

    @Test
    fun rightGoesAlongThePcSizeChoicesAndSteamCloudOnToOff() {
        showSettings(SaveScriptProfile, ScriptOptions(pcBackup = pcBackup))
        val sizes = pcBackup.sizeChoicesMb.map(SettingsTags::pcSizeMb)
        kit.focusTag(sizes.first())
        assertEquals(sizes, kit.walk(Key.DirectionRight))

        val cloud = listOf(true, false).map(SettingsTags::pcSteamCloud)
        kit.focusTag(cloud.first())
        assertEquals(cloud, kit.walk(Key.DirectionRight))
    }

    @Test
    fun noPcBackupSettingsMeansNoCard() {
        showSettings(SaveScriptProfile)

        listOf(true, false).forEach { rule.onNodeWithTag(SettingsTags.pcSteamCloud(it)).assertDoesNotExist() }
        rule.onNodeWithTag(SettingsTags.pcSizeMb(pcBackup.sizeMb)).assertDoesNotExist()
    }

    @Test
    fun noVersionThatCanSkipTheMenuMeansNoCard() {
        showSettings()

        listOf(true, false).forEach { rule.onNodeWithTag(SettingsTags.startWithoutMenu(it)).assertDoesNotExist() }
    }

    @Test
    fun aScriptWithOneModeHasNoStartModeCard() {
        showSettings(SaveScriptProfile)

        StartMode.entries.forEach { rule.onNodeWithTag(SettingsTags.startMode(it)).assertDoesNotExist() }
    }

    @Test
    fun configCardGoesRowByRowThenLivePoll() {
        showSettings(SaveScriptProfile, ScriptOptions(config = config))
        val expected = config.rows.map { SettingsTags.confKey(it.key.key, it.choices.first()) } +
            SettingsTags.livePoll(AppSettings.LIVE_POLL_CHOICES.first())
        kit.focusTag(expected.first())

        assertEquals(expected, kit.walk(Key.DirectionDown).take(expected.size))
    }

    @Test
    fun rightGoesAlongEachConfigRow() {
        showSettings(SaveScriptProfile, ScriptOptions(config = config))
        config.rows.forEach { row ->
            val chips = row.choices.map { SettingsTags.confKey(row.key.key, it) }
            kit.focusTag(chips.first())
            assertEquals(chips, kit.walk(Key.DirectionRight))
        }
    }

    @Test
    fun noConfigKeysMeansNoConfigCard() {
        showSettings(SaveScriptProfile)

        config.rows.forEach { rule.onNodeWithTag(SettingsTags.confKey(it.key.key, it.choices.first())).assertDoesNotExist() }
    }

    private val config = requireNotNull(
        ConfigOption.of("v0.1.8", requireNotNull(SaveScriptProfile.config).keys.map { ConfKeyValue(it, it.default, inFile = true) }),
    )

    private val pcBackup = PcBackupOption("1.4.0", listOf(10, 20, 50, 100, 200), sizeMb = 50, steamCloud = true)

    private companion object {
        const val INSTALL_ROOT = "/storage/emulated/0/Download/AynRamScript"
    }
}
