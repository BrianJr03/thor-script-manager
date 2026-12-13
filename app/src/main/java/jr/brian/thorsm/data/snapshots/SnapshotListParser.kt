package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppFlag
import jr.brian.thorsm.data.apps.AppNames
import jr.brian.thorsm.data.games.SkippedLine

/** savescript_list.txt as read: every snapshot and app backup in its order, and the lines that were skipped. */
data class SnapshotList(
    val snapshots: List<Snapshot>,
    val skipped: List<SkippedLine> = emptyList(),
    /** The whole app backups (`APP` lines, SaveScript with app backups, `list` with no emulator). */
    val appBackups: List<AppBackup> = emptyList(),
)

/**
 * Reads the list `savescript_ctl.sh list` writes: one `SNAP <emu> <id> <unix time> <bytes> <files> <emulator version>
 * <states>` line per snapshot, fields separated by spaces (SaveScript writes `_` for a space in the version and `-`
 * when it has none). The file is on shared storage, so nothing in it is trusted: ids must pass [SnapshotIds.isValid],
 * numbers must be whole, states 0 or 1, and a version that isn't short printable text is dropped. Lines that don't fit,
 * a second line for the same snapshot, and lines past [MAX_SNAPSHOTS] are skipped and returned in
 * [SnapshotList.skipped]. An empty file is an empty list: no snapshots yet.
 *
 * `APP <package> <id> <unix time> <bytes> <versionName> <flags>` lines are app backups ([SnapshotList.appBackups]),
 * checked the same way; up to [MAX_SNAPSHOTS] of them too.
 */
object SnapshotListParser {
    /** More than SaveScript keeps for every emulator together; the rest of a longer file is skipped. */
    const val MAX_SNAPSHOTS = 2_000

    private const val SNAP = "SNAP"
    private const val APP = "APP"
    private const val APP_FIELDS = 7
    private const val FIELDS = 8
    private const val NO_VERSION = "-"
    private const val STATES_ON = "1"
    private const val STATES_OFF = "0"
    private const val BYTE_ORDER_MARK = "\uFEFF"
    private val SEPARATOR = Regex("""[ \t]+""")
    private val WHOLE_NUMBER = Regex("""\d{1,18}""")
    private val VERSION = Regex("""[\x21-\x7E]{1,64}""")

    fun parse(text: String): SnapshotList {
        val snapshots = mutableListOf<Snapshot>()
        val apps = mutableListOf<AppBackup>()
        val skipped = mutableListOf<SkippedLine>()
        val seen = HashSet<Pair<String, String>>()
        val seenApps = HashSet<Pair<String, String>>()
        text.removePrefix(BYTE_ORDER_MARK).split('\n').forEachIndexed { index, raw ->
            val line = raw.removeSuffix("\r").trim()
            if (line.isEmpty()) return@forEachIndexed
            val number = index + 1
            if (line.startsWith("$APP ") || line.startsWith("$APP\t")) {
                when {
                    apps.size >= MAX_SNAPSHOTS -> skipped += SkippedLine(number, "more than $MAX_SNAPSHOTS app backups")
                    else -> when (val app = parseApp(line)) {
                        null -> skipped += SkippedLine(number, "app backup line not valid")
                        else -> if (seenApps.add(app.packageName to app.id)) {
                            apps += app
                        } else {
                            skipped += SkippedLine(number, "app backup listed twice")
                        }
                    }
                }
                return@forEachIndexed
            }
            when {
                snapshots.size >= MAX_SNAPSHOTS -> skipped += SkippedLine(number, "more than $MAX_SNAPSHOTS snapshots")
                else -> when (val row = parseLine(line)) {
                    is Row.Bad -> skipped += SkippedLine(number, row.reason)
                    is Row.Ok -> if (seen.add(row.snapshot.emulator to row.snapshot.id)) {
                        snapshots += row.snapshot
                    } else {
                        skipped += SkippedLine(number, "snapshot listed twice")
                    }
                }
            }
        }
        return SnapshotList(snapshots, skipped, apps)
    }

    /** An `APP` line, or null when a field isn't valid. */
    private fun parseApp(line: String): AppBackup? {
        val fields = line.split(SEPARATOR)
        if (fields.size != APP_FIELDS) return null
        val pkg = fields[1]
        val id = fields[2]
        val time = fields[3]
        val bytes = fields[4]
        val version = fields[5]
        return when {
            !AppNames.isValidPackage(pkg) -> null
            !SnapshotIds.isValid(id) -> null
            !WHOLE_NUMBER.matches(time) || !WHOLE_NUMBER.matches(bytes) -> null
            else -> AppBackup(
                packageName = pkg,
                id = id,
                time = time.toLong(),
                bytes = bytes.toLong(),
                versionName = version.takeIf { it != NO_VERSION && VERSION.matches(it) },
                flags = AppFlag.parse(fields[6]),
            )
        }
    }

    private sealed interface Row {
        data class Ok(val snapshot: Snapshot) : Row
        data class Bad(val reason: String) : Row
    }

    private fun parseLine(line: String): Row {
        val fields = line.split(SEPARATOR)
        if (fields[0] != SNAP) return Row.Bad("not a SNAP line")
        if (fields.size != FIELDS) return Row.Bad("${fields.size} fields, not $FIELDS")
        val emulator = fields[1]
        val id = fields[2]
        val time = fields[3]
        val bytes = fields[4]
        val files = fields[5]
        val version = fields[6]
        val states = fields[7]
        return when {
            !SnapshotIds.isValid(emulator) -> Row.Bad("emulator id '$emulator'")
            !SnapshotIds.isValid(id) -> Row.Bad("snapshot id '$id'")
            !WHOLE_NUMBER.matches(time) -> Row.Bad("time '$time'")
            !WHOLE_NUMBER.matches(bytes) -> Row.Bad("size '$bytes'")
            !WHOLE_NUMBER.matches(files) -> Row.Bad("files '$files'")
            states != STATES_ON && states != STATES_OFF -> Row.Bad("states '$states'")
            else -> Row.Ok(
                Snapshot(
                    emulator = emulator,
                    id = id,
                    time = time.toLong(),
                    bytes = bytes.toLong(),
                    files = files.toLong(),
                    emulatorVersion = version.takeIf { it != NO_VERSION && VERSION.matches(it) },
                    states = states == STATES_ON,
                ),
            )
        }
    }
}
