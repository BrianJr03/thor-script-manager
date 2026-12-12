package jr.brian.thorsm.ui.versions

import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.domain.InstalledVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A version folder the cleanup offers to remove, and how many bytes it takes. */
data class CleanupItem(val folder: String, val bytes: Long)

/** After an install: the other version folders to remove, newest first, and the ones ticked for Delete. */
data class CleanupOffer(val installed: String, val items: List<CleanupItem>, val ticked: Set<String>) {
    val tickedCount: Int get() = items.count { it.folder in ticked }
}

/** What the cleanup needs from the script's folders. */
interface CleanupSource {
    val scripts: StateFlow<ScriptSnapshot>

    /** The manual install, which the app never deletes; null when the script has none. */
    val legacyFolder: String?
    suspend fun sizeOf(folder: String): Long
    suspend fun delete(folder: String): Result<Unit>

    /** Forgets a deleted folder's file record. */
    suspend fun forget(folder: String)
    suspend fun refresh()
}

/**
 * The last step after an install: once the copy-settings and start offers are answered, offer to remove the other
 * version folders in one go. Works on the Versions page's [local] state ([VersionsLocal.cleanup] and its message).
 */
class VersionsCleanup(
    private val source: CleanupSource,
    private val local: MutableStateFlow<VersionsLocal>,
    private val scope: CoroutineScope,
    private val startWaitMs: Long = START_WAIT_MS,
) {
    /**
     * Opens the offer for the versions other than [installed]. With [startedNew] the new version was just started, so
     * this waits (up to [startWaitMs]) for it to become the active one: the version it replaced is then offered too.
     * Nothing opens when no version is left to offer.
     */
    fun open(installed: String, startedNew: Boolean) {
        scope.launch {
            if (startedNew) {
                withTimeoutOrNull(startWaitMs) { source.scripts.first { it.active.activeFolder == installed } }
                    ?: AppLog.i(TAG) { "$installed isn't active yet; offering the versions that aren't" }
            }
            val versions = candidates(source.scripts.value, installed, source.legacyFolder)
            if (versions.isEmpty()) return@launch
            val items = versions.map { CleanupItem(it.folderName, source.sizeOf(it.folderName)) }
            local.update { it.copy(cleanup = CleanupOffer(installed, items, items.map { item -> item.folder }.toSet())) }
        }
    }

    fun toggle(folder: String) {
        local.update { l ->
            val offer = l.cleanup ?: return@update l
            val ticked = if (folder in offer.ticked) offer.ticked - folder else offer.ticked + folder
            l.copy(cleanup = offer.copy(ticked = ticked))
        }
    }

    fun dismiss() {
        local.update { it.copy(cleanup = null) }
    }

    /** Deletes the ticked folders one by one, then says how it went in one message. */
    fun confirm() {
        val offer = local.value.cleanup ?: return
        val folders = offer.items.map { it.folder }.filter { it in offer.ticked }
        if (folders.isEmpty()) return
        local.update { it.copy(cleanup = null) }
        scope.launch {
            val failed = folders.filterNot { deleteOne(it) }
            source.refresh()
            val removed = folders.size - failed.size
            val message = if (failed.isEmpty()) {
                UiText.Plural(R.plurals.cleanup_removed, removed, listOf(removed))
            } else {
                UiText.Plural(R.plurals.cleanup_partly_removed, folders.size, listOf(removed, folders.size, failed.joinToString()))
            }
            local.update { it.copy(message = message) }
        }
    }

    private suspend fun deleteOne(folder: String): Boolean {
        // Checked again: the active version may have changed while the offer was open.
        if (folder == source.scripts.value.active.activeFolder) {
            AppLog.i(TAG) { "kept $folder: it is the active version" }
            return false
        }
        return source.delete(folder).fold(
            onSuccess = {
                // A folder copied in later under this name is then asked about, not blocked as changed.
                source.forget(folder)
                true
            },
            onFailure = { e ->
                AppLog.w(TAG, e) { "could not delete $folder" }
                false
            },
        )
    }

    companion object {
        /** How long to wait for a version that was just started to become the active one. */
        const val START_WAIT_MS = 15_000L
        private const val TAG = "VersionsCleanup"

        /** The versions to offer, newest first: every one but [installed], the active one, and the manual install. */
        fun candidates(snapshot: ScriptSnapshot, installed: String, legacyFolder: String?): List<InstalledVersion> =
            snapshot.versions.filter {
                it.folderName != installed && it.folderName != snapshot.active.activeFolder && it.folderName != legacyFolder
            }
    }
}
