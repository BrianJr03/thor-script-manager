package jr.brian.thorsm.data.profile

/**
 * Keeping one game's save the same in two apps (SaveScript's save sync): a `<groupPrefix><id>="<emu>=<key>|<emu>=<key>"`
 * line in the settings file per linked game, and [masterKey] (`SYNC=0`) to turn every link off. Only apps in [family]
 * can be linked, in pairs. ThorSM writes [requestFile] and runs [requestCommandId] for the first copy, and
 * [statusCommandId] (a list command) to read how each group is doing. A version knows it when its settings file or
 * example mentions [masterKey] or a [groupPrefix] line and its version line is at least [minVersion].
 */
data class SyncSpec(
    val masterKey: String,
    val groupPrefix: String,
    /** The apps that can share a save, in the order screens show them. */
    val family: List<String>,
    val statusCommandId: String,
    val requestCommandId: String,
    val requestFile: String,
    /** The first version whose copy keeps folders only the other app has and holds a copy that would shrink a save. */
    val minVersion: String,
)
