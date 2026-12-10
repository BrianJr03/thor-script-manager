package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.profile.ConfSwitch

/** Reads and edits `KEY=value` lines of a settings file (dropcache.conf's `APPS=`, ...). Every other line is kept as it is. */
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

    /**
     * [key]'s value the way SaveScript's `conf_get` reads it: the last uncommented `KEY=` line wins, and the value is
     * [unquote]d. Null when no line sets [key].
     */
    fun value(conf: String, key: String): String? {
        val pattern = activeLine(key)
        return conf.split('\n').map { it.replace(CR, "") }.lastOrNull { pattern.matches(it) }
            ?.let { unquote(pattern.matchEntire(it)!!.groupValues[2]) }
    }

    /**
     * A raw `KEY=` value as `conf_get` returns it: a value in `"` or `'` ends at its closing quote; an unquoted one
     * loses a trailing ` # comment` (or is empty when it starts with `#`) and trailing blanks.
     */
    fun unquote(raw: String): String {
        val v = raw.replace(CR, "").trimStart(' ', '\t')
        val quote = v.firstOrNull()?.takeIf { it == '"' || it == '\'' }
        if (quote != null) return v.substring(1).substringBefore(quote)
        if (v.startsWith('#')) return ""
        return v.replace(TRAILING_COMMENT, "").trimEnd(' ', '\t')
    }

    /**
     * Sets [key] to [value] in [conf], changing that one line and nothing else: the line the script reads (the last
     * uncommented `KEY=` line) gets the new value and keeps its indent, a trailing comment and its line ending. With
     * no such line, the first `#KEY=` line becomes it; with neither, the line is added at the end. [value] is written
     * as it is, so it must not need quotes.
     */
    fun withValue(conf: String, key: String, value: String): String {
        val lines = conf.split('\n').toMutableList()
        val active = activeLine(key)
        val target = lines.indexOfLast { active.matches(it.removeSuffix(CR)) }
        if (target >= 0) {
            val line = lines[target]
            val match = active.matchEntire(line.removeSuffix(CR))!!
            val ending = if (line.endsWith(CR)) CR else ""
            lines[target] = "${match.groupValues[1]}$key=$value${trailingComment(match.groupValues[2])}$ending"
            return lines.joinToString("\n")
        }
        // A file that ends its lines in CRLF gets a CRLF line.
        val ending = if (lines.any { it.endsWith(CR) }) CR else ""
        val commented = commentedLine(key)
        val disabled = lines.indexOfFirst { commented.matches(it.removeSuffix(CR)) }
        if (disabled >= 0) {
            val line = lines[disabled]
            lines[disabled] = "$key=$value${if (line.endsWith(CR)) CR else ""}"
        } else if (lines.last().isEmpty()) {
            lines.add(lines.lastIndex, "$key=$value$ending")
        } else {
            // No newline at the end: end the last line, then this one.
            lines[lines.lastIndex] = lines.last() + ending
            lines += "$key=$value$ending"
            lines += ""
        }
        return lines.joinToString("\n")
    }

    /** [switch] in the settings text [conf] (null: no settings file): on unless its `KEY=<off>` line is the one read. */
    fun isOn(conf: String?, switch: ConfSwitch): Boolean = conf?.let { value(it, switch.key) } != switch.off

    /**
     * [conf] with [switch] turned [on] or off. Off sets one `KEY=<off>` line ([withValue]: the example's `#KEY=` line
     * when there is no active one). On removes every active line so the default applies, leaving `#KEY=<off>` where the
     * first one was when no `#KEY=` line is left, so an off and on again gives the example back as it was.
     */
    fun withSwitch(conf: String, switch: ConfSwitch, on: Boolean): String {
        if (!on) return withValue(conf, switch.key, switch.off)
        val lines = conf.split('\n')
        val active = activeLine(switch.key)
        val commented = commentedLine(switch.key)
        val first = lines.indexOfFirst { active.matches(it.removeSuffix(CR)) }
        val keepHint = first >= 0 && lines.none { commented.matches(it.removeSuffix(CR)) }
        return lines.mapIndexedNotNull { i, line ->
            when {
                i == first && keepHint -> "#${switch.key}=${switch.off}${if (line.endsWith(CR)) CR else ""}"
                active.matches(line.removeSuffix(CR)) -> null
                else -> line
            }
        }.joinToString("\n")
    }

    /** The ` # comment` after a raw value, kept when the value changes; empty when it has none. */
    private fun trailingComment(raw: String): String {
        val v = raw.trimStart(' ', '\t')
        val quote = v.firstOrNull()?.takeIf { it == '"' || it == '\'' }
        val rest = if (quote == null) v else v.indexOf(quote, 1).let { if (it < 0) "" else v.substring(it + 1) }
        if (quote == null && rest.startsWith('#')) return " $rest"
        return TRAILING_COMMENT.find(rest)?.value.orEmpty()
    }

    /** `conf_get`'s line match: blanks, KEY, blanks, `=`. Group 1 is the indent, group 2 the raw value. */
    private fun activeLine(key: String) = Regex("""^([ \t]*)${Regex.escape(key)}[ \t]*=(.*)$""")

    private fun commentedLine(key: String) = Regex("""^[ \t]*#[ \t]*${Regex.escape(key)}[ \t]*=.*$""")

    private const val CR = "\r"
    private val TRAILING_COMMENT = Regex("""[ \t]+#.*$""")
}
