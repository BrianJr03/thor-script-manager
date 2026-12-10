package jr.brian.thorsm.data.games

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Names for the units SaveScript left unnamed (`-`), read from the save data itself through [read] (a device path to
 * its bytes, or null when the file is missing, unreadable or too big). Null means there's nothing better than the key:
 * the screens then show the key itself, which for a Switch save is its 16-digit title id.
 *
 * - A PSP save is a folder with a PARAM.SFO; its TITLE is the game's name.
 * - A memory card goes by its file name (`Mcd001.ps2`), since it holds many games.
 * - A PC game's save folder goes by the folder's name (`Balatro`).
 */
class GameNames(private val read: (path: String) -> ByteArray?) {
    fun nameOf(unit: GameUnit): String? = unit.name ?: when (unit.kind) {
        GameKind.CARD, GameKind.PC -> unit.path.trimEnd(PATH_SEPARATOR).substringAfterLast(PATH_SEPARATOR).ifEmpty { null }
        GameKind.SAVE -> read("${unit.path.trimEnd(PATH_SEPARATOR)}$PATH_SEPARATOR$PARAM_SFO")?.let(ParamSfo::title)
        GameKind.STATE, GameKind.SHARED -> null
    }

    /** [list] with every unit's name filled in where one can be found. */
    fun named(list: GamesList): GamesList = list.copy(units = list.units.map { it.copy(name = nameOf(it)) })

    companion object {
        const val PARAM_SFO = "PARAM.SFO"

        /** The largest PARAM.SFO read; a PSP save's is about 4 KB. */
        const val MAX_SFO_BYTES = 64 * 1024L
        private const val PATH_SEPARATOR = '/'
        private const val ROOT_STORAGE = "/data/media/"
        private const val APP_STORAGE = "/storage/emulated/"

        /**
         * [path] the way an app reaches it: internal storage as root sees it (`/data/media/0/...`) is
         * `/storage/emulated/0/...` to an app with all-files access. Other paths are returned as they are.
         */
        fun appPath(path: String): String =
            if (path.startsWith(ROOT_STORAGE)) APP_STORAGE + path.removePrefix(ROOT_STORAGE) else path
    }
}

/**
 * Reads values from a PSP PARAM.SFO: a 20-byte header (`\0PSF`, version, key table offset, data table offset, entry
 * count, little-endian), then 16-byte entries (key offset, format, length, max length, data offset). Text values are
 * UTF-8 by the format; titles that aren't valid UTF-8 are read as Shift-JIS ([GameText.decode]).
 */
object ParamSfo {
    const val TITLE = "TITLE"
    private const val MAGIC = 0x46535000
    private const val HEADER_SIZE = 20
    private const val ENTRY_SIZE = 16
    private const val KEY_TABLE_AT = 8
    private const val DATA_TABLE_AT = 12
    private const val COUNT_AT = 16
    private const val FORMAT_AT = 2
    private const val LENGTH_AT = 4
    private const val DATA_AT = 12
    private const val MAX_ENTRIES = 256

    /** Text not ended by a zero byte. */
    private const val FORMAT_TEXT_RAW = 0x0004

    /** Text ended by a zero byte. */
    private const val FORMAT_TEXT = 0x0204
    private const val U16_MASK = 0xFFFF

    fun title(sfo: ByteArray): String? = text(sfo, TITLE)

    /** The text value of [key], or null when [sfo] isn't a PARAM.SFO, has no text under [key], or it's blank. */
    fun text(sfo: ByteArray, key: String): String? {
        if (sfo.size < HEADER_SIZE) return null
        val buffer = ByteBuffer.wrap(sfo).order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.getInt(0) != MAGIC) return null
        val keyTable = buffer.getInt(KEY_TABLE_AT)
        val dataTable = buffer.getInt(DATA_TABLE_AT)
        val count = buffer.getInt(COUNT_AT)
        if (keyTable !in 0..sfo.size || dataTable !in 0..sfo.size || count !in 0..MAX_ENTRIES) return null
        for (i in 0 until count) {
            val entry = HEADER_SIZE + i * ENTRY_SIZE
            if (entry + ENTRY_SIZE > sfo.size) return null
            val keyAt = keyTable + (buffer.getShort(entry).toInt() and U16_MASK)
            if (zeroEnded(sfo, keyAt, sfo.size)?.let { String(it, Charsets.US_ASCII) } != key) continue
            val format = buffer.getShort(entry + FORMAT_AT).toInt() and U16_MASK
            if (format != FORMAT_TEXT && format != FORMAT_TEXT_RAW) return null
            val start = dataTable.toLong() + buffer.getInt(entry + DATA_AT)
            val end = start + buffer.getInt(entry + LENGTH_AT)
            if (start < 0 || end < start || end > sfo.size) return null
            val bytes = zeroEnded(sfo, start.toInt(), end.toInt()) ?: return null
            return GameText.clean(GameText.decode(bytes)).ifEmpty { null }
        }
        return null
    }

    /** The bytes of [bytes] from [start] up to the first zero byte or [end]; null when [start] is out of range. */
    private fun zeroEnded(bytes: ByteArray, start: Int, end: Int): ByteArray? {
        if (start !in 0..end || end > bytes.size) return null
        var stop = start
        while (stop < end && bytes[stop] != 0.toByte()) stop++
        return bytes.copyOfRange(start, stop)
    }
}

/** Text from save data, which Japanese games often write in Shift-JIS rather than UTF-8. */
object GameText {
    private val SHIFT_JIS: Charset? = listOf("windows-31j", "Shift_JIS")
        .firstNotNullOfOrNull { runCatching { Charset.forName(it) }.getOrNull() }
    private val CONTROL = Regex("""[\p{Cntrl}\s]+""")

    /** [bytes] as UTF-8 when they are valid UTF-8, else as Shift-JIS when they are valid Shift-JIS, else UTF-8 anyway. */
    fun decode(bytes: ByteArray): String =
        strict(bytes, Charsets.UTF_8) ?: SHIFT_JIS?.let { strict(bytes, it) } ?: String(bytes, Charsets.UTF_8)

    /** [text] on one line: control characters and runs of blanks become one space, and the ends are trimmed. */
    fun clean(text: String): String = text.replace(CONTROL, " ").trim()

    private fun strict(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }
}
