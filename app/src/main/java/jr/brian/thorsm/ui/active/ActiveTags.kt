package jr.brian.thorsm.ui.active

/**
 * Test tags for the Active controls and cards, `section.kind.id` (see FocusOrderTestKit in the unit tests). The
 * focus-order tests and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep them stable.
 */
object ActiveTags {
    private const val PREFIX = "active"
    private const val BUTTON = "$PREFIX.button"
    private const val CARD = "$PREFIX.card"

    const val OPEN_BROWSE = "$BUTTON.open_browse"
    const val ACTIVE_CARD = "$CARD.active"
    const val LAST_RAN = "$CARD.last_ran"
    const val LIVE_MEMORY = "$CARD.live_memory"

    /** A command button on the Controls card, by the command's id. */
    fun command(id: String): String = "$BUTTON.command_${id.lowercase()}"
}
