package jr.brian.thorsm.ui.browse

/**
 * Test tags for the Browse list and a script page's actions, `section.kind.id` (see FocusOrderTestKit in the unit
 * tests). The focus-order tests and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep
 * them stable.
 */
object BrowseTags {
    private const val PREFIX = "browse"
    private const val BUTTON = "$PREFIX.button"
    private const val CARD = "$PREFIX.card"

    const val REFRESH = "$BUTTON.refresh"
    const val ALL_SCRIPTS = "$BUTTON.all_scripts"
    const val MAKE_ACTIVE = "$BUTTON.make_active"

    /** A script's card in the list, by profile id. */
    fun script(profileId: String): String = "$CARD.script_$profileId"
}
