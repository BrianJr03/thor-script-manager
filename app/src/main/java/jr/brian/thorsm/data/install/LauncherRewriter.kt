package jr.brian.thorsm.data.install

/**
 * Points a release launcher (a 2-line `# comment` + `sh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh <cmd> ...` file)
 * at another copy of dropcache_ctl.sh. Only the path changes; the comment and the arguments stay as they are. CRLF line
 * endings are stripped, since `sh` would read the `\r` as part of the last argument.
 */
object LauncherRewriter {
    private val CTL_PATH = Regex("""(?<=^|\s)\S*dropcache_ctl\.sh(?=\s|$)""")

    /** Returns the rewritten text, or null if this file has no `sh .../dropcache_ctl.sh` line to rewrite. */
    fun rewrite(text: String, ctlPath: String): String? {
        val lines = text.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        var changed = false
        val out = lines.map { line ->
            if (line.trimStart().startsWith("sh ") && CTL_PATH.containsMatchIn(line)) {
                changed = true
                CTL_PATH.replace(line) { ctlPath }
            } else {
                line
            }
        }
        return if (changed) out.joinToString("\n") else null
    }
}
