package jr.brian.thorsm.ui.tools.sync

/** Test tags for the Sync groups card and its editor, `section.kind.id` like ToolsTags; keep them stable. */
object SyncTags {
    private const val PREFIX = "sync"
    private const val BUTTON = "$PREFIX.button"
    private const val ROW = "$PREFIX.row"

    const val LINK_GAME = "$BUTTON.link_game"
    const val EDITOR_BACK = "$BUTTON.editor_back"
    const val EDITOR_LINK = "$BUTTON.editor_link"
    const val EDITOR_TRY_AGAIN = "$BUTTON.editor_try_again"
    const val EDITOR_REFRESH = "$BUTTON.editor_refresh"
    const val DISMISS = "$BUTTON.dismiss"
    const val SHRINK_CONFIRM = "$BUTTON.shrink_confirm"
    const val OPEN_NOTIFICATION_SETTINGS = "$BUTTON.open_notification_settings"

    fun game(key: String): String = "$ROW.game.$key"
    fun useSave(emulator: String): String = "$BUTTON.use_save.$emulator"
    fun pause(id: String): String = "$BUTTON.pause.$id"
    fun unlink(id: String): String = "$BUTTON.unlink.$id"
    fun choose(id: String): String = "$BUTTON.choose.$id"
    fun undo(id: String): String = "$BUTTON.undo.$id"
    fun syncNow(id: String): String = "$BUTTON.sync_now.$id"
}
