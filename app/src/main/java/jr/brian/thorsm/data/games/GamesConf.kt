package jr.brian.thorsm.data.games

import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.conf.WatchListParser
import jr.brian.thorsm.data.profile.GamesSpec

/**
 * Reads and writes an emulator's games line in the settings file, `GAMES_<id>="key1|key2"`, the way SaveScript reads it
 * (`conf_get`: the last uncommented line wins, quotes are taken off). Without the line, or with an empty one, nothing of
 * that emulator is backed up. Only that one line ever changes ([ConfEditor.withValue]).
 */
object GamesConf {
    private const val SEPARATOR = "|"
    private const val DOUBLE_QUOTE = '"'
    private const val SINGLE_QUOTE = '\''

    /** The line's key: `GAMES_<emulator>`. */
    fun key(spec: GamesSpec, emulator: String): String = spec.keyPrefix + emulator

    /** The keys in [emulator]'s line, in its order; null when it has no line or an empty one, so nothing is backed up. */
    fun chosen(conf: String, spec: GamesSpec, emulator: String): List<String>? =
        ConfEditor.value(conf, key(spec, emulator))?.split(SEPARATOR)?.filter { it.isNotEmpty() }?.distinct()?.ifEmpty { null }

    /**
     * [conf] with [emulator]'s line set to [ticked]. [listed] is every key the games list has for it: a key in the line
     * that the list doesn't have (a game whose save is gone for now) is kept, while a listed key that isn't ticked is
     * dropped. Keys already in the line keep their place and new ones follow in [ticked]'s order, so saving the same
     * choice again writes the same bytes.
     *
     * Throws [IllegalArgumentException] when nothing is ticked (that would back up nothing), for an emulator id
     * SaveScript would skip, or for keys it can't hold.
     */
    fun withChosen(conf: String, spec: GamesSpec, emulator: String, ticked: List<String>, listed: Set<String>): String {
        require(WatchListParser.isValidId(emulator)) { "not an emulator id: $emulator" }
        require(ticked.isNotEmpty()) { "no games ticked for $emulator" }
        val bad = ticked.filterNot(GamesListParser::isValidKey)
        require(bad.isEmpty()) { "keys SaveScript can't hold: $bad" }
        val tickedSet = ticked.toSet()
        val kept = chosen(conf, spec, emulator).orEmpty().filter { it !in listed || it in tickedSet }
        val keys = (kept + ticked).distinct()
        return ConfEditor.withValue(conf, key(spec, emulator), quoted(keys.joinToString(SEPARATOR)))
    }

    /**
     * [value] in quotes, so spaces and `#` stay part of it: double quotes, or single ones when a key holds a double
     * quote. `conf_get` ends a quoted value at the first matching quote and has no escapes, so a value with both kinds
     * can't be written.
     */
    private fun quoted(value: String): String {
        val quote = when {
            DOUBLE_QUOTE !in value -> DOUBLE_QUOTE
            SINGLE_QUOTE !in value -> SINGLE_QUOTE
            else -> throw IllegalArgumentException("keys with both ' and \" can't be written")
        }
        return "$quote$value$quote"
    }
}
