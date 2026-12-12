package jr.brian.thorsm.ui.panel

/**
 * Test tags for the control panel (bottom screen, or the side panel on one screen), `section.kind.id` (see
 * FocusOrderTestKit in the unit tests). The focus-order tests and adb/uiautomator runs (tags are resource ids there)
 * find controls by these, so keep them stable.
 */
object PanelTags {
    private const val PREFIX = "panel"
    private const val BUTTON = "$PREFIX.button"
    private const val CARD = "$PREFIX.card"
    private const val ROW = "$PREFIX.row"

    const val SCRIPTS = "$CARD.scripts"
    const val MEMORY = "$CARD.memory"
    const val SCRIPT_USE = "$CARD.script_use"
    const val NOTE = "$CARD.note"
    const val MORE = "$BUTTON.more"

    /** A script's row in the open scripts list, by profile id. */
    fun script(id: String): String = "$ROW.script_$id"

    /** A command's big button, by the command's id. */
    fun command(id: String): String = "$BUTTON.command_${id.lowercase()}"

    /** A command in the More list, by the command's id. */
    fun moreCommand(id: String): String = "$ROW.more_${id.lowercase()}"
}
