package jr.brian.thorsm.data.games

import jr.brian.thorsm.data.conf.WatchListParser

/** What a unit in the games list holds, by the word SaveScript writes for it. */
enum class GameKind(val word: String) {
    /** One game's save data. */
    SAVE("save"),

    /** One game's save states, when SaveScript lists them apart from its save. */
    STATE("state"),

    /** The emulator's shared system data (the `_shared` unit), not one game's. */
    SHARED("shared"),

    /** A memory card file, which can hold many games and is backed up whole. */
    CARD("card"),

    /** One save folder of a Windows PC game in a Wine prefix (GameHub Lite, GameNative); see [PcLocation]. */
    PC("pc");

    companion object {
        fun of(word: String): GameKind? = entries.firstOrNull { it.word == word }
    }
}

/**
 * One thing SaveScript can back up for an emulator: a game, the shared data or a memory card. Lines with the same
 * emulator and key are one unit (a save and its states).
 */
data class GameUnit(
    val emulator: String,
    /** The text the `GAMES_<id>` line holds for it, exactly as SaveScript wrote it. */
    val key: String,
    val kind: GameKind,
    /** The size of all its lines together. */
    val bytes: Long,
    /** When it last changed, in seconds since 1970: the newest of its lines. */
    val mtime: Long,
    /** Its main path on the device: the save's when it has one. */
    val path: String,
    /** Its name, or null when SaveScript left it to ThorSM (`-`). */
    val name: String?,
) {
    /** The container and folder of a [GameKind.PC] unit, from its key; null for every other kind. */
    val pcLocation: PcLocation? get() = if (kind == GameKind.PC) PcLocation.of(key) else null
}

/** What SaveScript found when it looked for an emulator's games (an `EMU` line). */
enum class EmulatorScan(val word: String) {
    /** Its save folders were read; no units means it has no saves yet. */
    SCANNED("scanned"),
    NOT_INSTALLED("not_installed"),

    /** Installed, but none of its save folders exist (none picked in the emulator, say). */
    NO_FOLDER("no_folder"),

    /** Not in the enabled list, so it wasn't looked at. */
    DISABLED("disabled");

    companion object {
        fun of(word: String): EmulatorScan? = entries.firstOrNull { it.word == word }
    }
}

/** A line of the games list that was skipped, with why. Line numbers start at 1. */
data class SkippedLine(val number: Int, val reason: String)

/** savescript_games.txt as read: when SaveScript wrote it, with which version, and every unit in its order. */
data class GamesList(
    /** When the list was written, in seconds since 1970. */
    val time: Long,
    val version: String,
    val units: List<GameUnit>,
    val skipped: List<SkippedLine> = emptyList(),
    /** What SaveScript found for each emulator it wrote an `EMU` line for; empty from a version that writes none. */
    val scans: Map<String, EmulatorScan> = emptyMap(),
    /**
     * When each emulator's lines were made, in seconds since 1970, from the `EMU` line's 4th field (SaveScript 0.1.7);
     * only for the lines that have one.
     */
    val scanTimes: Map<String, Long> = emptyMap(),
) {
    /** The emulators with an `EMU` line or units, in the order they first appear. */
    val emulators: List<String> get() = (scans.keys + units.map { it.emulator }).distinct()

    fun unitsOf(emulator: String): List<GameUnit> = units.filter { it.emulator == emulator }

    /**
     * The list says something about [emulator]: it has its `EMU` line or units, or it comes from a version that writes
     * no `EMU` lines. A list made one emulator at a time (`games <emu>`) over a missing file holds only that emulator.
     */
    fun covers(emulator: String): Boolean = scans.isEmpty() || emulator in scans || units.any { it.emulator == emulator }

    /**
     * When [emulator]'s lines were made, in seconds since 1970: its own scan time, else the list's [time] (a 3-field
     * `EMU` line, or a version without them). Null when the list doesn't [cover][covers] it.
     */
    fun scannedAt(emulator: String): Long? = scanTimes[emulator] ?: time.takeIf { covers(emulator) }
}

/**
 * Reads the list `savescript_ctl.sh games all` (or `games <emu>`) writes, any SaveScript version. The first line is `GAMES<TAB><unix time><TAB><version>`; each
 * unit is `GAME<TAB><emu><TAB><key><TAB><kind><TAB><bytes><TAB><mtime><TAB><path><TAB><name or ->`. The name is last
 * and keeps any tabs in it. An optional `EMU<TAB><emu><TAB><status>[<TAB><unix time>]` line says what SaveScript found for an
 * emulator ([EmulatorScan]) and, from SaveScript 0.1.7, when it looked ([GamesList.scanTimes]). Lines that don't fit are skipped and returned in [GamesList.skipped]; so are lines of a type this
 * version doesn't know, so later SaveScript versions can add some.
 *
 * A PC game's line (SaveScript 0.1.5) has the same fields, with kind `pc` and a key
 * `<container>:<path in drive_c>` ([PcLocation]); one without both parts is skipped.
 *
 * Lines with the same emulator and key are one unit, whether SaveScript lists a game's states apart or folds them in:
 * their sizes add up, the newest time wins, and the path and name come from the save line (any line but a state).
 */
object GamesListParser {
    private const val HEADER = "GAMES"
    private const val GAME = "GAME"
    private const val EMU = "EMU"
    private const val EMU_FIELDS = 3
    private const val EMU_TIME_FIELD = 3
    private const val TAB = "\t"
    private const val NO_NAME = "-"
    private const val HEADER_FIELDS = 3
    private const val GAME_FIELDS = 8
    private const val PATH_START = '/'
    private const val BYTE_ORDER_MARK = "\uFEFF"

    /** Characters a key can't hold: SaveScript splits the `GAMES_<id>` value at `|`, and lines at tabs and newlines. */
    private val NOT_IN_KEY = charArrayOf('|', '\t', '\n', '\r', '\u0000')
    private val WHOLE_NUMBER = Regex("""\d{1,18}""")

    /** Seconds with an optional fraction (`stat` and `find -printf %T@` write either); the fraction is dropped. */
    private val SECONDS = Regex("""(\d{1,12})(\.\d+)?""")

    /** The list in [text], or null when its first line isn't a GAMES header (not a games list at all). */
    fun parse(text: String): GamesList? {
        val lines = text.removePrefix(BYTE_ORDER_MARK).split('\n').map { it.removeSuffix("\r") }
        val header = lines.first().split(TAB)
        if (header.size < HEADER_FIELDS || header[0] != HEADER) return null
        val time = header[1].toSeconds() ?: return null
        val skipped = mutableListOf<SkippedLine>()
        val rows = mutableListOf<GameUnit>()
        val scans = LinkedHashMap<String, EmulatorScan>()
        val scanTimes = HashMap<String, Long>()
        lines.drop(1).forEachIndexed { index, line ->
            if (line.isBlank()) return@forEachIndexed
            when (val row = parseLine(line)) {
                is Row.Ok -> rows += row.unit
                is Row.Scan -> {
                    scans[row.emulator] = row.scan
                    row.time?.let { scanTimes[row.emulator] = it } ?: scanTimes.remove(row.emulator)
                }
                is Row.Bad -> skipped += SkippedLine(index + 2, row.reason)
            }
        }
        return GamesList(time, header[2], group(rows), skipped, scans, scanTimes)
    }

    /** Whether SaveScript can hold [key] in a `GAMES_<id>` line. */
    fun isValidKey(key: String): Boolean = key.isNotEmpty() && key.none { it in NOT_IN_KEY }

    private sealed interface Row {
        data class Ok(val unit: GameUnit) : Row
        data class Scan(val emulator: String, val scan: EmulatorScan, val time: Long?) : Row
        data class Bad(val reason: String) : Row
    }

    private fun parseLine(line: String): Row = when (line.substringBefore(TAB)) {
        GAME -> parseGame(line)
        EMU -> parseScan(line)
        else -> Row.Bad("not a GAME or EMU line")
    }

    /**
     * `EMU<TAB><emu><TAB><status>`, then from SaveScript 0.1.7 the scan time. A time that isn't one is left out (the
     * line still counts); fields after it are for later versions.
     */
    private fun parseScan(line: String): Row {
        val fields = line.split(TAB)
        if (fields.size < EMU_FIELDS) return Row.Bad("${fields.size} fields, not $EMU_FIELDS")
        val scan = EmulatorScan.of(fields[2])
        return when {
            !WatchListParser.isValidId(fields[1]) -> Row.Bad("emulator id '${fields[1]}'")
            scan == null -> Row.Bad("status '${fields[2]}'")
            else -> Row.Scan(fields[1], scan, fields.getOrNull(EMU_TIME_FIELD)?.toSeconds())
        }
    }

    private fun parseGame(line: String): Row {
        val fields = line.split(TAB, limit = GAME_FIELDS)
        if (fields.size < GAME_FIELDS) return Row.Bad("${fields.size} fields, not $GAME_FIELDS")
        val emulator = fields[1]
        val key = fields[2]
        val word = fields[3]
        val size = fields[4]
        val time = fields[5]
        val path = fields[6]
        val name = fields[7].trim()
        val kind = GameKind.of(word)
        val bytes = size.toWholeNumber()
        val mtime = time.toSeconds()
        return when {
            !WatchListParser.isValidId(emulator) -> Row.Bad("emulator id '$emulator'")
            !isValidKey(key) -> Row.Bad("empty key, or one with '|'")
            kind == null -> Row.Bad("kind '$word'")
            kind == GameKind.PC && PcLocation.of(key) == null -> Row.Bad("pc key '$key' without a container")
            bytes == null -> Row.Bad("size '$size'")
            mtime == null -> Row.Bad("time '$time'")
            !path.startsWith(PATH_START) -> Row.Bad("path '$path'")
            else -> Row.Ok(GameUnit(emulator, key, kind, bytes, mtime, path, name.takeIf { it.isNotEmpty() && it != NO_NAME }))
        }
    }

    /** Folds lines with the same emulator and key into one unit, in the order each first appears. */
    private fun group(rows: List<GameUnit>): List<GameUnit> =
        rows.groupBy { it.emulator to it.key }.values.map { same ->
            val main = same.firstOrNull { it.kind != GameKind.STATE } ?: same.first()
            main.copy(
                bytes = same.sumOf { it.bytes },
                mtime = same.maxOf { it.mtime },
                name = main.name ?: same.firstNotNullOfOrNull { it.name },
            )
        }

    private fun String.toWholeNumber(): Long? = takeIf { WHOLE_NUMBER.matches(it) }?.toLongOrNull()

    private fun String.toSeconds(): Long? = SECONDS.matchEntire(this)?.groupValues?.get(1)?.toLongOrNull()
}
