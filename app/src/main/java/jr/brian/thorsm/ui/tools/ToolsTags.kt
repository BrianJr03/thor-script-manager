package jr.brian.thorsm.ui.tools

/**
 * Test tags for the Tools controls and its pickers, `section.kind.id` (see FocusOrderTestKit in the unit tests). The
 * focus-order tests and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep them stable.
 */
object ToolsTags {
    private const val PREFIX = "tools"
    private const val BUTTON = "$PREFIX.button"
    private const val CHIP = "$PREFIX.chip"
    private const val CARD = "$PREFIX.card"
    private const val ROW = "$PREFIX.row"

    const val OPEN_APPS = "$BUTTON.open_apps"
    const val OPEN_EMULATORS = "$BUTTON.open_emulators"
    const val RUN_REPORT = "$BUTTON.run_report"
    const val VIEW_REPORT = "$BUTTON.view_report"
    const val SEND_DEVICE_REPORT = "$BUTTON.send_device_report"

    const val APPS_SAVE = "$BUTTON.apps_save"
    const val APPS_CLOSE = "$BUTTON.apps_close"
    const val APPS_TRY_AGAIN = "$BUTTON.apps_try_again"

    const val EMULATORS_SAVE = "$BUTTON.emulators_save"
    const val EMULATORS_CANCEL = "$BUTTON.emulators_cancel"

    const val GAMES_SAVE = "$BUTTON.games_save"
    const val GAMES_CANCEL = "$BUTTON.games_cancel"
    const val GAMES_TICK_SHOWN = "$BUTTON.games_tick_shown"
    const val GAMES_TRY_AGAIN = "$BUTTON.games_try_again"

    /** The bar and note over the last games list while it's made again. */
    const val GAMES_UPDATING = "$CARD.games_updating"

    /** The centered indicator while there's no games list to show yet. */
    const val GAMES_LOADING = "$CARD.games_loading"

    const val REPORT_SHARE = "$BUTTON.report_share"
    const val REPORT_CLOSE = "$BUTTON.report_close"
    const val REPORT_TEXT = "$CARD.report_text"

    /** An installed app in the apps picker. */
    fun app(packageName: String): String = "$ROW.app_$packageName"

    /** An emulator in the emulators picker. */
    fun emulator(id: String): String = "$ROW.emulator_$id"

    /** An emulator's Games button in the emulators picker. */
    fun emulatorGames(id: String): String = "$BUTTON.games_$id"

    /** An emulator on the Watched emulators card, which opens its games picker. */
    fun emulatorChip(id: String): String = "$CHIP.emulator_$id"

    /** A games filter chip. */
    fun gamesFilter(filter: GamesFilter): String = "$CHIP.games_filter_${filter.name.lowercase()}"

    /** A game in the games picker. */
    fun game(key: String): String = "$ROW.game_$key"

    /** A container's header in the games picker ([ContainerGroup.id]). */
    fun container(id: String): String = "$ROW.container_$id"
}
