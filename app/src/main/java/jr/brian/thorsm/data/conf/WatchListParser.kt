package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.profile.WatchListSpec

/** One item line: `EMU_retroarch="com.retroarch|..."` is id `retroarch` for the app `com.retroarch`. */
data class WatchItem(val id: String, val packageName: String)

/** A settings file's watch list, read the way the script reads it. */
data class WatchList(
    /** Every usable item line, in the order the ids first appear. */
    val items: List<WatchItem>,
    /** The ids in the enabled line, in its order, including any without an item line. */
    val listed: List<String>,
    /** The enabled line is empty or missing and the script then uses every item. */
    val all: Boolean,
) {
    /** The items the script acts on. */
    val enabled: List<WatchItem> get() = if (all) items else listed.toSet().let { ids -> items.filter { it.id in ids } }

    fun isEnabled(id: String): Boolean = if (all) items.any { it.id == id } else id in listed

    /** Ids in the enabled line with no item line: the script skips them, and a save keeps them. */
    val unknown: List<String> get() = if (all) emptyList() else items.map { it.id }.toSet().let { ids -> listed.filter { it !in ids } }
}

/**
 * Reads and writes a [WatchListSpec] in a settings file the way SaveScript's savescript_ctl.sh does: item lines are
 * `<prefix><id>=` with an id of letters, digits, `.`, `_` and `-` (`defined_emus`); the last line for an id wins and its
 * value's package is the text before the first `|`, which must be letters, digits, `.` and `_` (`emu_spec`); the
 * enabled line's ids are separated by commas or spaces, and ids that aren't valid are skipped (`enabled_emus`).
 */
object WatchListParser {
    private val ID = Regex("""[A-Za-z0-9._-]+""")
    private val PACKAGE = Regex("""[A-Za-z0-9._]+""")
    private val ID_SEPARATORS = charArrayOf(',', ' ')
    private const val CURRENT_DIR = "."
    private const val PARENT_DIR = ".."
    private const val PACKAGE_END = '|'
    private const val ID_JOIN = ","

    fun parse(conf: String, spec: WatchListSpec): WatchList {
        val itemLine = Regex("""^[ \t]*${Regex.escape(spec.itemPrefix)}([A-Za-z0-9._-]*)[ \t]*=(.*)$""")
        // Insertion order is the first line for an id; a later line for it replaces the value, as in the script.
        val values = LinkedHashMap<String, String>()
        conf.split('\n').forEach { line ->
            val match = itemLine.matchEntire(line.replace("\r", "")) ?: return@forEach
            val id = match.groupValues[1]
            if (isValidId(id)) values[id] = ConfEditor.unquote(match.groupValues[2])
        }
        val items = values.mapNotNull { (id, value) ->
            value.substringBefore(PACKAGE_END).takeIf { PACKAGE.matches(it) }?.let { WatchItem(id, it) }
        }
        val raw = ConfEditor.value(conf, spec.enabledKey).orEmpty()
        val listed = raw.split(*ID_SEPARATORS).filter(::isValidId).distinct()
        return WatchList(items, listed, all = raw.isEmpty() && spec.emptyMeansAll)
    }

    /**
     * [conf] with its enabled line set to [ids] (invalid ones dropped, the rest in the order given). Only that line
     * changes (see [ConfEditor.withValue]).
     */
    fun withEnabled(conf: String, spec: WatchListSpec, ids: List<String>): String =
        ConfEditor.withValue(conf, spec.enabledKey, ids.filter(::isValidId).distinct().joinToString(ID_JOIN))

    /** `valid_id`: not empty, only letters, digits, `.`, `_` and `-`, and not `.` or `..`. */
    fun isValidId(id: String): Boolean = ID.matches(id) && id != CURRENT_DIR && id != PARENT_DIR
}
