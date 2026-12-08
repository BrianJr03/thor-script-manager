package jr.brian.thorsm.data.conf

/** Reads and edits the `APPS=` line of dropcache.conf. Every other line is kept as it is. */
object ConfEditor {
    /** The app the script watches when dropcache.conf has no APPS line (dropcache_body.sh's default). */
    const val DEFAULT_APP = "com.droiddeck.launcher"

    private val ACTIVE_APPS = Regex("""^\s*APPS\s*=(.*)$""")
    private val COMMENTED_APPS = Regex("""^\s*#\s*APPS\s*=.*$""")
    private val PACKAGE_CHARS = Regex("[^A-Za-z0-9._]")

    /** The apps in the first uncommented APPS line, or null when there is none (the script uses [DEFAULT_APP]). */
    fun apps(conf: String): List<String>? {
        val line = conf.lineSequence().map { it.trimEnd('\r') }.firstNotNullOfOrNull { ACTIVE_APPS.matchEntire(it) }
            ?: return null
        return parseList(line.groupValues[1]).ifEmpty { null }
    }

    /**
     * Writes `APPS=<apps>` into [conf] (a dropcache.conf, or dropcache.conf.example to start a new one). Replaces the
     * first uncommented APPS line and drops any later ones; with none, the first `#APPS=` line becomes the new line;
     * with neither, the line is appended. An empty [apps] comments the line out, so the default applies again.
     */
    fun withApps(conf: String, apps: List<String>): String {
        val clean = apps.map { it.replace(PACKAGE_CHARS, "") }.filter { it.isNotEmpty() }.distinct()
        val newLine = if (clean.isEmpty()) "#APPS=$DEFAULT_APP" else "APPS=${clean.joinToString(",")}"
        val lines = conf.replace("\r\n", "\n").split('\n').toMutableList()
        val active = lines.indices.filter { ACTIVE_APPS.matches(lines[it]) }
        when {
            active.isNotEmpty() -> {
                lines[active.first()] = newLine
                active.drop(1).reversed().forEach { lines.removeAt(it) }
            }
            clean.isEmpty() -> Unit
            else -> {
                val commented = lines.indexOfFirst { COMMENTED_APPS.matches(it) }
                if (commented >= 0) {
                    lines[commented] = newLine
                } else {
                    if (lines.lastOrNull()?.isEmpty() == true) lines.removeAt(lines.lastIndex)
                    lines += newLine
                    lines += ""
                }
            }
        }
        return lines.joinToString("\n")
    }

    private fun parseList(value: String): List<String> =
        value.split(',').map { it.trim().replace(PACKAGE_CHARS, "") }.filter { it.isNotEmpty() }
}
