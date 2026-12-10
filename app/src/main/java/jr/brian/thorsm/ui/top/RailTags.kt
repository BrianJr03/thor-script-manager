package jr.brian.thorsm.ui.top

/**
 * Test tags for the rail, `section.kind.id` (see FocusOrderTestKit in the unit tests). The focus-order tests and
 * adb/uiautomator runs (tags are resource ids there) find rail items by these, so keep them stable.
 */
object RailTags {
    private const val ITEM = "rail.item"

    fun item(section: TopSection): String = "$ITEM.${section.route}"
}
