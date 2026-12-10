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

    /** An emulator in the browser's first step. */
    fun emulator(id: String): String = "$ROW.emulator_$id"

    /** A snapshot in an emulator's list. */
    fun snapshot(id: String): String = "$ROW.snapshot_$id"
}
