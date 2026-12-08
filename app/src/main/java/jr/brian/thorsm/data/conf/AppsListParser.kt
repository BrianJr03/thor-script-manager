package jr.brian.thorsm.data.conf

/**
 * Reads dropcache_apps.txt (written by `dropcache_ctl.sh apps`): a header, then one package name per line, indented
 * by two spaces, after the line that ends with `by package name:`.
 */
object AppsListParser {
    private const val LIST_HEADER_SUFFIX = "by package name:"
    private val PACKAGE = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$""")

    fun parse(text: String): List<String> {
        val lines = text.lines().map { it.trimEnd('\r') }
        val header = lines.indexOfFirst { it.trimEnd().endsWith(LIST_HEADER_SUFFIX) }
        if (header < 0) return emptyList()
        return lines.drop(header + 1)
            .map { it.trim() }
            .filter { PACKAGE.matches(it) }
            .distinct()
    }
}
