package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.games.GamesConf
import jr.brian.thorsm.data.games.GamesListParser
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.GamesSpec
import jr.brian.thorsm.data.profile.SyncSpec
import jr.brian.thorsm.data.profile.WatchListSpec
import jr.brian.thorsm.data.sync.SyncGroupIds

/** One app's side of a linked game: the emulator id and the game's key in its games list (a Switch title id). */
data class SyncLink(val emulator: String, val key: String)

/**
 * A `SYNC_<id>` line: the game linked across [members]. [paused] lines are ones ThorSM turned off (see
 * [SyncConf.PAUSED_PREFIX]): SaveScript skips them, ThorSM keeps showing them so they can be turned on again.
 */
data class SyncGroupLine(val id: String, val members: List<SyncLink>, val paused: Boolean = false) {
    /** The key both apps share; a group of the Switch 2 pair has the same title id on both sides. */
    val key: String get() = members.first().key
}

/** A `SYNC_` line that was skipped, with why. */
data class SkippedSyncLine(val id: String, val reason: String)

/** The sync lines of a settings file. [enabled] is false when `SYNC=0` turns every link off. */
data class SyncLines(
    val enabled: Boolean,
    val groups: List<SyncGroupLine>,
    val skipped: List<SkippedSyncLine> = emptyList(),
) {
    fun group(id: String): SyncGroupLine? = groups.firstOrNull { it.id == id }

    /** The group that already links [key] for [emulator], if any. */
    fun groupOf(emulator: String, key: String): SyncGroupLine? = groups.firstOrNull { g -> g.members.any { it.emulator == emulator && it.key == key } }
}

/**
 * Reads and writes save sync lines in a settings file the way SaveScript reads them (`conf_get`: the last uncommented
 * line for an id wins, quotes come off): `SYNC_<id>="<emu>=<key>|<emu>=<key>"`, ids of 1 to 16 lowercase letters and
 * digits. Linking writes the line with [ConfEditor.withValue] and makes sure SaveScript backs the game up in both apps
 * (their `GAMES_` lines and the enabled line), since it skips a group it doesn't watch. Unlinking only takes the line
 * out: no save, games line or snapshot is touched.
 */
object SyncConf {
    /** Marks a group line ThorSM paused. SaveScript reads it as a comment. */
    const val PAUSED_PREFIX = "#paused "
    private const val MASTER_OFF = "0"
    private const val MEMBER_SEPARATOR = "|"
    private const val KEY_SEPARATOR = "="
    private const val DOUBLE_QUOTE = "\""
    private const val ID_PREFIX = "g"
    private const val MEMBERS = 2

    /**
     * Whether a version can link games: its settings text or its example names the master key or a group line, and its
     * [version] line is at least [SyncSpec.minVersion] (older ones copy a save in a way that can break a game).
     */
    fun supported(settings: String?, example: String?, version: String?, spec: SyncSpec): Boolean =
        version != null && VersionFolders.versionKey(version) >= VersionFolders.versionKey(spec.minVersion) &&
            listOfNotNull(settings, example).any { text -> ConfKeys.mentions(text, spec.masterKey) || anyGroupLine(spec).containsMatchIn(text) }

    fun isValidId(id: String): Boolean = SyncGroupIds.isValid(id)

    /** Every group in [conf], active ones in the order of their lines and then the paused ones. */
    fun read(conf: String, spec: SyncSpec): SyncLines {
        val active = LinkedHashMap<String, String>()
        val paused = LinkedHashMap<String, String>()
        val activeLine = groupLine(spec)
        val pausedLine = pausedLine(spec)
        lines(conf).forEach { line ->
            activeLine.matchEntire(line)?.let { active[it.groupValues[2]] = it.groupValues[3] }
            pausedLine.matchEntire(line)?.let { paused[it.groupValues[1]] = it.groupValues[2] }
        }
        val skipped = mutableListOf<SkippedSyncLine>()
        fun parsed(id: String, raw: String, isPaused: Boolean): SyncGroupLine? =
            when (val result = members(ConfEditor.unquote(raw), spec)) {
                is Parsed.Ok -> SyncGroupLine(id, result.members, isPaused)
                is Parsed.Bad -> null.also { skipped += SkippedSyncLine(id, result.reason) }
            }
        val groups = active.mapNotNull { (id, raw) -> parsed(id, raw, isPaused = false) } +
            paused.filterKeys { it !in active }.mapNotNull { (id, raw) -> parsed(id, raw, isPaused = true) }
        val enabled = ConfEditor.value(conf, spec.masterKey)?.trim() != MASTER_OFF
        return SyncLines(enabled, groups, skipped)
    }

    /** An id no `SYNC_` line in [conf] uses yet, active, paused or commented out: `g1`, `g2`, ... */
    fun nextId(conf: String, spec: SyncSpec): String {
        val any = anyGroupLine(spec)
        val used = lines(conf).mapNotNull { any.matchEntire(it)?.groupValues?.get(1) }.toSet()
        return generateSequence(1) { it + 1 }.map { "$ID_PREFIX$it" }.first { it !in used }
    }

    /**
     * [conf] with [members] linked as group [id], ready for SaveScript to keep in sync: the group line, each member's
     * key added to its `GAMES_` line (keeping every key already there), and each member turned on in the enabled line
     * when the script doesn't watch it yet. Throws [IllegalArgumentException] for a group SaveScript would skip.
     */
    fun withGroup(
        conf: String,
        spec: SyncSpec,
        games: GamesSpec,
        watch: WatchListSpec,
        id: String,
        members: List<SyncLink>,
    ): String {
        require(isValidId(id)) { "not a sync id: $id" }
        val problem = (members(value(members), spec) as? Parsed.Bad)?.reason
        require(problem == null) { "group $id can't be linked: $problem" }
        var text = ConfEditor.withValue(conf, spec.groupPrefix + id, DOUBLE_QUOTE + value(members) + DOUBLE_QUOTE)
        members.forEach { member ->
            val chosen = GamesConf.chosen(text, games, member.emulator).orEmpty()
            if (member.key !in chosen) {
                text = GamesConf.withChosen(text, games, member.emulator, chosen + member.key, listed = emptySet())
            }
        }
        val list = WatchListParser.parse(text, watch)
        val missing = members.map { it.emulator }.filterNot(list::isEnabled)
        if (missing.isNotEmpty()) {
            // An empty enabled line means every emulator: writing only the missing ones would turn the rest off.
            val base = if (list.all) list.items.map { it.id } else list.listed
            text = WatchListParser.withEnabled(text, watch, base + missing)
        }
        return text
    }

    /**
     * [conf] with group [id] paused (its line kept behind [PAUSED_PREFIX], so SaveScript skips it) or turned on again.
     * Unchanged when there's nothing to change.
     */
    fun withPaused(conf: String, spec: SyncSpec, id: String, paused: Boolean): String {
        val lines = conf.split('\n').toMutableList()
        val activeLine = groupLine(spec)
        val pausedLine = pausedLine(spec)
        if (paused) {
            val targets = lines.indices.filter { i -> activeLine.matchEntire(lines[i].removeSuffix(CR))?.groupValues?.get(2) == id }
            if (targets.isEmpty()) return conf
            // The last line is the one SaveScript reads; earlier ones would take over if left active.
            val last = targets.last()
            val match = activeLine.matchEntire(lines[last].removeSuffix(CR))!!
            val ending = if (lines[last].endsWith(CR)) CR else ""
            lines[last] = "${match.groupValues[1]}$PAUSED_PREFIX${spec.groupPrefix}$id=${match.groupValues[3]}$ending"
            targets.dropLast(1).reversed().forEach { lines.removeAt(it) }
        } else {
            val targets = lines.indices.filter { i -> pausedLine.matchEntire(lines[i].removeSuffix(CR))?.groupValues?.get(1) == id }
            if (targets.isEmpty()) return conf
            // The last paused line is the one [read] shows; older ones for the id go, so they can't come back later.
            val target = targets.last()
            val line = lines[target]
            val ending = if (line.endsWith(CR)) CR else ""
            lines[target] = line.removeSuffix(CR).replaceFirst(PAUSED_PREFIX, "") + ending
            targets.dropLast(1).reversed().forEach { lines.removeAt(it) }
        }
        return lines.joinToString("\n")
    }

    /** [conf] without group [id]'s lines, active or paused. Everything else, its games and saves included, stays. */
    fun withoutGroup(conf: String, spec: SyncSpec, id: String): String {
        val activeLine = groupLine(spec)
        val pausedLine = pausedLine(spec)
        return conf.split('\n').filterNot { line ->
            val plain = line.removeSuffix(CR)
            activeLine.matchEntire(plain)?.groupValues?.get(2) == id || pausedLine.matchEntire(plain)?.groupValues?.get(1) == id
        }.joinToString("\n")
    }

    /** The group line's value: `bananative=0100ABCD12345000|asterwake=0100ABCD12345000`. */
    fun value(members: List<SyncLink>): String = members.joinToString(MEMBER_SEPARATOR) { "${it.emulator}$KEY_SEPARATOR${it.key}" }

    private sealed interface Parsed {
        data class Ok(val members: List<SyncLink>) : Parsed
        data class Bad(val reason: String) : Parsed
    }

    private fun members(value: String, spec: SyncSpec): Parsed {
        val parts = value.split(MEMBER_SEPARATOR)
        if (parts.size != MEMBERS) return Parsed.Bad("needs $MEMBERS apps, has ${parts.size}")
        val members = parts.map { part ->
            val emulator = part.substringBefore(KEY_SEPARATOR, missingDelimiterValue = "").trim()
            val key = part.substringAfter(KEY_SEPARATOR, missingDelimiterValue = "").trim()
            if (emulator.isEmpty() || key.isEmpty()) return Parsed.Bad("'$part' is not <app>=<key>")
            if (DOUBLE_QUOTE in key || !GamesListParser.isValidKey(key)) return Parsed.Bad("'$key' is not a game key")
            SyncLink(emulator, key)
        }
        return when {
            members.any { it.emulator !in spec.family } -> Parsed.Bad("only ${spec.family.joinToString()} can be linked")
            members.map { it.emulator }.distinct().size != MEMBERS -> Parsed.Bad("the same app twice")
            else -> Parsed.Ok(members)
        }
    }

    private fun lines(conf: String): List<String> = conf.split('\n').map { it.removeSuffix(CR) }

    /** Group 1 the indent, 2 the id, 3 the raw value. */
    private fun groupLine(spec: SyncSpec) = Regex("""^([ \t]*)${Regex.escape(spec.groupPrefix)}([a-z0-9]{1,16})[ \t]*=(.*)$""")

    /** Group 1 the id, 2 the raw value. */
    private fun pausedLine(spec: SyncSpec) =
        Regex("""^[ \t]*${Regex.escape(PAUSED_PREFIX)}${Regex.escape(spec.groupPrefix)}([a-z0-9]{1,16})[ \t]*=(.*)$""")

    /** A group line in any form: active, paused or commented out. Group 1 is the id. */
    private fun anyGroupLine(spec: SyncSpec) =
        Regex("""^[ \t]*(?:#[^\n]*?)?${Regex.escape(spec.groupPrefix)}([a-z0-9]{1,16})[ \t]*=.*$""", RegexOption.MULTILINE)

    private const val CR = "\r"
}
