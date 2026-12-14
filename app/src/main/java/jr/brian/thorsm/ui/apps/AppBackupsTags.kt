package jr.brian.thorsm.ui.apps

/**
 * Test tags for the App backups card and picker, `section.kind.id` (see FocusOrderTestKit in the unit tests). The
 * focus-order tests and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep them stable.
 */
object AppBackupsTags {
    private const val PREFIX = "app_backups"
    private const val BUTTON = "$PREFIX.button"

    const val OPEN = "$BUTTON.open"
    const val CLOSE = "$BUTTON.close"
    const val REFRESH = "$BUTTON.refresh"
    const val DISMISS = "$BUTTON.dismiss"
    const val TRY_AGAIN = "$BUTTON.try_again"
    const val SEARCH = "$PREFIX.field.search"
    const val SKIP_GAMES = "$PREFIX.check.skip_games"
    const val LOADING = "$PREFIX.note.loading"
    const val PROGRESS = "$PREFIX.card.progress"

    /** An app in the picker. */
    fun app(packageName: String): String = "$PREFIX.row.app_$packageName"

    fun filter(filter: AppsFilter): String = "$PREFIX.chip.filter_${filter.name.lowercase()}"
}
