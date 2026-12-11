package jr.brian.thorsm.ui.snapshots

/**
 * Test tags for the Snapshots card and browser, `section.kind.id` (see FocusOrderTestKit in the unit tests). The
 * focus-order tests and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep them stable.
 */
object SnapshotsTags {
    private const val PREFIX = "snapshots"
    private const val BUTTON = "$PREFIX.button"
    private const val ROW = "$PREFIX.row"

    const val OPEN = "$BUTTON.open"
    const val CLOSE = "$BUTTON.close"
    const val ALL_EMULATORS = "$BUTTON.all_emulators"
    const val REFRESH = "$BUTTON.refresh"
    const val COPY_BACK = "$BUTTON.copy_back"
    const val COPY_START = "$BUTTON.copy_start"

    /** An emulator in the browser's first step. */
    fun emulator(id: String): String = "$ROW.emulator_$id"

    /** A snapshot in an emulator's list. */
    fun snapshot(id: String): String = "$ROW.snapshot_$id"

    /** Copy save to…: a game, a target app, a container, a file of the review, and a target profile chip. */
    fun copyGame(key: String): String = "$ROW.copy_game_$key"

    fun copyApp(id: String): String = "$ROW.copy_app_$id"

    fun copyContainer(id: String): String = "$ROW.copy_container_$id"

    fun copyFile(path: String): String = "$ROW.copy_file_$path"

    fun copyProfile(name: String): String = "$PREFIX.chip.copy_profile_$name"
}
