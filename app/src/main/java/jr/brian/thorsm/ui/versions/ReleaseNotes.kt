package jr.brian.thorsm.ui.versions

/**
 * Release notes as text to read in the app. GitHub renders HTML in a release body, so authors add centered badges and
 * links (AynRamScript ends with an Obtainium button whose link is thousands of characters long). Those HTML tags and
 * comments are dropped, a `<br>` becomes a line break, and runs of blank lines shrink to one. Anything else in angle
 * brackets ("unpack it into <your folder>") stays.
 */
object ReleaseNotesText {
    private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val LINE_BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val HTML_TAG = Regex(
        "</?(?:a|abbr|b|blockquote|center|code|details|div|em|h[1-6]|hr|i|img|kbd|li|ol|p|picture|pre|source|span|strong|" +
            "sub|summary|sup|table|tbody|td|th|thead|tr|u|ul)\\b[^>]*>",
        RegexOption.IGNORE_CASE,
    )
    private val BLANK_RUN = Regex("\n{3,}")

    fun readable(notes: String): String = notes
        .replace(COMMENT, "")
        .replace(LINE_BREAK, "\n")
        .replace(HTML_TAG, "")
        .lines()
        .joinToString("\n") { it.trimEnd() }
        .replace(BLANK_RUN, "\n\n")
        .trim()
}
