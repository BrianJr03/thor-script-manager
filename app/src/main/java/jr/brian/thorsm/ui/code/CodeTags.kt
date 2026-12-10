package jr.brian.thorsm.ui.code

/**
 * Test tags for the Code controls, `section.kind.id` (see FocusOrderTestKit in the unit tests). The focus-order tests
 * and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep them stable.
 */
object CodeTags {
    private const val PREFIX = "code"
    private const val CHIP = "$PREFIX.chip"
    private const val ROW = "$PREFIX.row"

    const val EXPLANATION = "$PREFIX.card.explanation"

    /** A version chip, by folder name. */
    fun version(folder: String): String = "$CHIP.version_$folder"

    /** A file chip, by file name. */
    fun file(name: String): String = "$CHIP.file_$name"

    /** A line of the open file, by its number. */
    fun line(number: Int): String = "$ROW.line_$number"
}
