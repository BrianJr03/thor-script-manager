package jr.brian.thorsm.data.install

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.profile.AynRamScriptProfile

/**
 * Points a release launcher (a 2-line `# comment` + `sh <dropcache_ctl.sh> <cmd> ...` file) at another copy of
 * dropcache_ctl.sh. Only the word `sh` runs and the `NAME=value` words before `sh` change; the comment and the
 * arguments stay as they are. CRLF line endings are stripped, since `sh` would read the `\r` as part of the last
 * argument.
 *
 * Two launcher forms are known:
 * - up to 8.5: `sh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh start plus > /dev/null 2>&1 &`
 * - 8.6 and later: `sh "$(find /sdcard/Download/ /sdcard/ -maxdepth 3 -name dropcache_ctl.sh ... | head -n 1)" start ...`
 *
 * In both, the whole first word after `sh` (the bare path, or the quoted `find` lookup) becomes the single-quoted
 * [ctlPath]. Touching only the `dropcache_ctl.sh` inside the `find` would turn `-name dropcache_ctl.sh` into a path that
 * `find -name` never matches, and the launcher would run `sh ""`.
 */
object LauncherRewriter {
    /** Leading space, any `NAME=value` words, `sh`, then its first word: single-quoted, double-quoted or bare. */
    private val SH_TARGET = Regex(
        """^(\s*)((?:[A-Za-z_][A-Za-z0-9_]*=[^\s'"]*\s+)*)(sh\s+)('[^']*'|"[^"]*"|[^\s'"]+)(?=\s|$)""",
    )
    private val ASSIGNMENT_SPACE = Regex("""\s+""")
    private const val ASSIGNMENT = '='
    private const val SEPARATOR = " "

    /**
     * Returns the rewritten text, or null if this file has no `sh <entry>` line to rewrite. [entry] is the profile's
     * control script name (AynRamScript's dropcache_ctl.sh by default). [env] goes in front of `sh`, replacing any
     * word that sets the same name, so rewriting a rewritten launcher changes nothing.
     */
    fun rewrite(
        text: String,
        ctlPath: String,
        entry: String = AynRamScriptProfile.entry,
        env: List<String> = emptyList(),
    ): String? {
        env.forEach { require(ShellSafe.isSafeAssignment(it)) { "not a safe setting: $it" } }
        val lines = text.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val quoted = quote(ctlPath)
        val envNames = env.map(::nameOf).toSet()
        var changed = false
        val out = lines.map { line ->
            val match = SH_TARGET.find(line)
            if (match != null && runsEntry(match.groupValues[4], entry)) {
                changed = true
                val kept = match.groupValues[2].split(ASSIGNMENT_SPACE).filter { it.isNotEmpty() && nameOf(it) !in envNames }
                val prefix = (kept + env).joinToString("") { it + SEPARATOR }
                match.groupValues[1] + prefix + match.groupValues[3] + quoted + line.substring(match.range.last + 1)
            } else {
                line
            }
        }
        return if (changed) out.joinToString("\n") else null
    }

    private fun nameOf(assignment: String): String = assignment.substringBefore(ASSIGNMENT)

    private fun runsEntry(word: String, entry: String): Boolean =
        if (word.startsWith('\'') || word.startsWith('"')) word.contains(entry) else word.endsWith(entry)

    private fun quote(path: String): String = "'" + path.replace("'", """'\''""") + "'"
}
