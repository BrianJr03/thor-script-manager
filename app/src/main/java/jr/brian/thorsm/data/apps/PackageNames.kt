package jr.brian.thorsm.data.apps

/**
 * Package names in text a script wrote, like AynRamScript's status line ("running (pid 18342), plus. Watching
 * app.gamenative dev.eden.eden_emulator.nightly"), and the same text with app names in their place. The script's own
 * files are never changed; this only changes what ThorSM shows.
 *
 * A package counts only as a whole token. Before it: the start, a space, an opening bracket or quote, a comma or a
 * semicolon. After it: the end, a space, a comma or a semicolon, with closing punctuation allowed in between. So
 * `(com.foo.bar),` and `com.foo.bar.` count, while `/data/com.foo.bar`, `com.foo.bar:remote` and `com.foo.bar.1` don't.
 */
object PackageNames {
    private val PACKAGE = Regex(
        """(?<![^\s(\[{"',;])[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+(?=[.:!?)\]}"']*(?:[\s,;]|$))""",
    )

    /** Every token in [text] shaped like a package name, installed or not. */
    fun findIn(text: String): Set<String> = PACKAGE.findAll(text).mapTo(mutableSetOf()) { it.value }

    /**
     * [text] with each package in [names] swapped for its app name. A package missing from [names], or with a blank
     * name, stays as it is. Packages with only spaces between them (a list, like the apps the script watches) are joined
     * with [separator] once one of them has a name, since app names can have spaces in them.
     */
    fun withAppNames(text: String, names: Map<String, String>, separator: String): String {
        if (names.isEmpty()) return text
        val runs = runs(text, PACKAGE.findAll(text).toList())
        if (runs.isEmpty()) return text
        val out = StringBuilder()
        var copied = 0
        runs.forEach { run ->
            val start = run.first().range.first
            val end = run.last().range.last + 1
            out.append(text, copied, start)
            val named = run.map { names[it.value]?.takeIf(String::isNotBlank) }
            if (named.all { it == null }) {
                out.append(text, start, end)
            } else {
                run.zip(named).joinTo(out, separator) { (match, name) -> name ?: match.value }
            }
            copied = end
        }
        out.append(text, copied, text.length)
        return out.toString()
    }

    /** [matches] grouped into runs: matches with only spaces between them share a run. */
    private fun runs(text: String, matches: List<MatchResult>): List<List<MatchResult>> {
        val runs = mutableListOf<MutableList<MatchResult>>()
        matches.forEach { match ->
            val current = runs.lastOrNull()
            if (current != null && text.substring(current.last().range.last + 1, match.range.first).isBlank()) {
                current += match
            } else {
                runs += mutableListOf(match)
            }
        }
        return runs
    }
}
