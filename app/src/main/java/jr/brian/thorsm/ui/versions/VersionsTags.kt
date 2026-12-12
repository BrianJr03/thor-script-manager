package jr.brian.thorsm.ui.versions

/**
 * Test tags for a script page's versions and releases, `section.kind.id` (see FocusOrderTestKit in the unit tests).
 * The focus-order tests and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep them
 * stable.
 */
object VersionsTags {
    private const val PREFIX = "versions"
    private const val BUTTON = "$PREFIX.button"
    private const val CARD = "$PREFIX.card"

    const val REFRESH = "$BUTTON.refresh"
    const val DISMISS_MESSAGE = "$BUTTON.dismiss_message"

    /** An installed version's card, by folder name. */
    fun installed(folder: String): String = "$CARD.installed_$folder"

    /** A version's row in the offer to remove old versions, by folder name. */
    fun cleanup(folder: String): String = "$PREFIX.row.cleanup_$folder"

    /** A release's card, by tag. */
    fun release(tag: String): String = "$CARD.release_$tag"
}
