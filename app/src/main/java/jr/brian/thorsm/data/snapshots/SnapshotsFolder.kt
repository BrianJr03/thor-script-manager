package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.games.GameNames
import jr.brian.thorsm.data.profile.SnapshotsSpec
import java.io.File

/** Where a script keeps its snapshots ([SnapshotsSpec]), and the header file of each one. */
object SnapshotsFolder {
    /** The header next to each snapshot: `<folder>/<emulator>/<id>.meta`. */
    const val META_SUFFIX = ".meta"

    private const val SEPARATOR = '/'
    private const val PARENT_DIR = ".."
    private val CONTROL = Regex("""\p{Cntrl}""")

    /**
     * The folder in [conf] (the settings text the script reads, null without one), read the way SaveScript's
     * `load_conf` does: [SnapshotsSpec.destKey]'s value, [SnapshotsSpec.defaultDest] when it's missing or empty, without
     * trailing `/`. Null when it isn't an absolute path ThorSM can look in: relative, with a `..` part or a control
     * character.
     */
    fun of(conf: String?, spec: SnapshotsSpec): String? {
        var dest = conf?.let { ConfEditor.value(it, spec.destKey) }.orEmpty().ifEmpty { spec.defaultDest }
        while (dest.length > 1 && dest.endsWith(SEPARATOR)) dest = dest.dropLast(1)
        val usable = dest.startsWith(SEPARATOR) && dest.split(SEPARATOR).none { it == PARENT_DIR } && !CONTROL.containsMatchIn(dest)
        return dest.takeIf { usable }
    }

    /**
     * [snapshot]'s header file under [folder], as the app reaches it ([GameNames.appPath]). The ids were checked when
     * the list was read ([SnapshotIds.isValid]), so the path stays inside [folder].
     */
    fun metaFile(folder: String, snapshot: Snapshot): File {
        require(SnapshotIds.isValid(snapshot.emulator) && SnapshotIds.isValid(snapshot.id)) { "not a valid snapshot id" }
        return File(GameNames.appPath("$folder$SEPARATOR${snapshot.emulator}$SEPARATOR${snapshot.id}$META_SUFFIX"))
    }
}
