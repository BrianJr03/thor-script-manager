package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.profile.AynRamScriptProfile

/**
 * Points a release launcher (a 2-line `# comment` + `sh <dropcache_ctl.sh> <cmd> ...` file) at another copy of
 * dropcache_ctl.sh. Only the word `sh` runs changes; the comment and the arguments stay as they are. CRLF line endings
 * are stripped, since `sh` would read the `\r` as part of the last argument.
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
    /** `sh`, then its first word: a single-quoted string, a double-quoted string, or a bare word. */
    private val SH_TARGET = Regex("""^(\s*sh\s+)('[^']*'|"[^"]*"|[^\s'"]+)(?=\s|$)""")

    /**
     * Returns the rewritten text, or null if this file has no `sh <entry>` line to rewrite. [entry] is the profile's
     * control script name (AynRamScript's dropcache_ctl.sh by default).
     */
    fun rewrite(text: String, ctlPath: String, entry: String = AynRamScriptProfile.entry): String? {
        val lines = text.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val quoted = quote(ctlPath)
        var changed = false
        val out = lines.map { line ->
            val match = SH_TARGET.find(line)
            if (match != null && runsEntry(match.groupValues[2], entry)) {
                changed = true
                match.groupValues[1] + quoted + line.substring(match.range.last + 1)
            } else {
                line
            }
        }
        return if (changed) out.joinToString("\n") else null
    }

    private fun runsEntry(word: String, entry: String): Boolean =
        if (word.startsWith('\'') || word.startsWith('"')) word.contains(entry) else word.endsWith(entry)

    private fun quote(path: String): String = "'" + path.replace("'", """'\''""") + "'"
}
