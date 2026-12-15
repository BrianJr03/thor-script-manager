package jr.brian.thorsm.ui.settings

import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.data.settings.StartMode

/**
 * Test tags for the Settings controls, `section.kind.id` (see FocusOrderTestKit in the unit tests). The focus-order
 * tests and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep them stable.
 */
object SettingsTags {
    private const val PREFIX = "settings"
    private const val CHIP = "$PREFIX.chip"
    private const val BUTTON = "$PREFIX.button"

    fun defaultPackage(choice: DefaultPackage): String = "$CHIP.default_package_${choice.name.lowercase()}"

    fun startMode(choice: StartMode): String = "$CHIP.start_mode_${choice.name.lowercase()}"

    fun startWithoutMenu(on: Boolean): String = "$CHIP.start_without_menu_${onOff(on)}"

    fun notification(on: Boolean): String = "$CHIP.notification_${onOff(on)}"

    fun pcSizeMb(mb: Int): String = "$CHIP.pc_size_${mb}_mb"

    fun pcSteamCloud(on: Boolean): String = "$CHIP.pc_steam_cloud_${onOff(on)}"

    fun appKeep(count: Int): String = "$CHIP.app_keep_$count"

    /** A chip of a generic setting ([ConfigCard]): its key and value, lowercased. */
    fun confKey(key: String, value: String): String = "$CHIP.conf_${key.lowercase()}_${value.lowercase()}"

    fun livePoll(seconds: Int): String = "$CHIP.live_poll_$seconds"

    fun secondDisplay(on: Boolean): String = "$CHIP.second_display_${onOff(on)}"

    fun releaseAlerts(on: Boolean): String = "$CHIP.release_alerts_${onOff(on)}"

    fun restartIfStopped(on: Boolean): String = "$CHIP.restart_if_stopped_${onOff(on)}"

    const val OPEN_NOTIFICATION_SETTINGS = "$BUTTON.open_notification_settings"
    const val GRANT_STORAGE = "$BUTTON.grant_storage"
    const val REFRESH = "$BUTTON.refresh"
    const val CHECK_FOR_UPDATES = "$BUTTON.check_for_updates"
    const val INSTALL_UPDATE = "$BUTTON.install_update"
    const val REPLAY_TOUR = "$BUTTON.replay_tour"

    private fun onOff(on: Boolean) = if (on) "on" else "off"
}
