package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.games.GamesListParser
import java.io.File
import java.io.IOException

/**
 * What ThorSM takes from a snapshot's header: the snapshot and emulator it names, as written (only compared with the
 * list's line, see [belongsTo]), why it was taken and which games it holds. Each is null when the header doesn't say;
 * [reason] and [games] also when what it says isn't valid.
 */
data class SnapshotMeta(
    val id: String?,
    val emulator: String?,
    val reason: SnapshotReason?,
    val games: SnapshotGames?,
) {
    /** True unless it names a different snapshot or emulator than [snapshot] (whose ids are valid ones). */
    fun belongsTo(snapshot: Snapshot): Boolean =
        (id == null || id == snapshot.id) && (emulator == null || emulator == snapshot.emulator)
}

/**
 * Reads the header of SaveScript's `<id>.meta`: the `key=value` lines before the `manifest:` line (id, emu, package,
 * time, bytes, files, version, states, games, format, reason, ctl), as data only. The file is on shared storage, where
 * any app with storage access can change it, so nothing in it is trusted: the first line for a key wins (like
 * SaveScript's `meta_field`), lines past [MAX_HEADER_LINES] or longer than [MAX_LINE_CHARS] are ignored, ids must pass
 * [SnapshotIds.isValid], a reason must be one SaveScript writes, and games keys must be keys a games line can hold
 * ([GamesListParser.isValidKey]), at most [MAX_GAMES] of them.
 */
object SnapshotMetaParser {
    const val MANIFEST = "manifest:"
    const val MAX_HEADER_LINES = 64
    const val MAX_LINE_CHARS = 16_384
    const val MAX_GAMES = 1_000

    /** The most read from a header file: enough for [MAX_HEADER_LINES] long lines. */
    const val MAX_HEADER_BYTES = 64 * 1024

    private const val KEY_ID = "id"
    private const val KEY_EMULATOR = "emu"
    private const val KEY_REASON = "reason"
    private const val KEY_GAMES = "games"
    private const val EVERYTHING = "*"
    private const val GAMES_SEPARATOR = '|'
    private const val MAX_KEY_CHARS = 256
    private const val BYTE_ORDER_MARK = "\uFEFF"
    private val KEY = Regex("""[a-z]{1,16}""")

    fun parse(header: String): SnapshotMeta {
        val values = HashMap<String, String>()
        for (raw in header.removePrefix(BYTE_ORDER_MARK).split('\n').take(MAX_HEADER_LINES)) {
            val line = raw.removeSuffix("\r")
            if (line == MANIFEST) break
            if (line.length > MAX_LINE_CHARS) continue
            val equals = line.indexOf('=')
            if (equals <= 0) continue
            val key = line.substring(0, equals)
            if (KEY.matches(key) && key !in values) values[key] = line.substring(equals + 1)
        }
        return SnapshotMeta(
            id = values[KEY_ID],
            emulator = values[KEY_EMULATOR],
            reason = values[KEY_REASON]?.let(SnapshotReason::of),
            games = values[KEY_GAMES]?.let(::games),
        )
    }

    /** `*` is everything; otherwise the valid keys, in order, once each. Null when none is valid. */
    private fun games(value: String): SnapshotGames? {
        if (value == EVERYTHING) return SnapshotGames.Everything
        val keys = value.split(GAMES_SEPARATOR)
            .filter { it.length <= MAX_KEY_CHARS && GamesListParser.isValidKey(it) && it != EVERYTHING }
            .distinct()
            .take(MAX_GAMES)
        return keys.takeIf { it.isNotEmpty() }?.let { SnapshotGames.Chosen(it) }
    }

    /**
     * The start of [file], at most [MAX_HEADER_BYTES], where its header is ([parse] stops at `manifest:`). Null when it
     * is missing or can't be read.
     */
    fun readHeader(file: File): String? {
        if (!file.isFile) return null
        return try {
            file.inputStream().use { input ->
                val bytes = ByteArray(MAX_HEADER_BYTES)
                var read = 0
                while (read < bytes.size) {
                    val n = input.read(bytes, read, bytes.size - read)
                    if (n < 0) break
                    read += n
                }
                String(bytes, 0, read, Charsets.UTF_8)
            }
        } catch (e: IOException) {
            AppLog.w(TAG, e) { "cannot read $file" }
            null
        }
    }

    private const val TAG = "SnapshotMetaParser"
}
