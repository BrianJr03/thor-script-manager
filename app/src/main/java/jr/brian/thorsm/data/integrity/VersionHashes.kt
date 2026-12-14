package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.install.VersionFolders
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * One profile's records of its version folders' files: what ThorSM installed, or what the user chose to trust. One
 * file per version folder in [recordsDir], in the app's private storage where other apps can't change it. A version
 * folder's record is named by its lowercase name, since shared storage ignores case.
 *
 * [onUnreadable] hears about a record that can't be read; that folder then counts as unrecorded. A folder the script
 * updated from its own menu also has a [VersionLabels] entry with the version it holds now.
 */
class VersionHashes(
    private val folders: VersionFolders,
    private val recordsDir: File,
    private val io: CoroutineDispatcher,
    private val onUnreadable: (File, Throwable?) -> Unit = { _, _ -> },
) {
    private val excluded = FolderHashes.excludedNames(folders.profile)
    private val labels = VersionLabels(recordsDir)

    /** [folder]'s files now against its record. Reads and hashes them off the main thread. */
    suspend fun check(folder: String): FolderCheck = withContext(io) {
        FolderHashes.compare(read(folder), hashesOf(folders.folder(folder)))
    }

    /** Records [folder]'s files as they are now, for a version the user chose to trust. */
    suspend fun recordNow(folder: String): Result<Unit> = withContext(io) {
        runCatching { write(folder, hashesOf(folders.folder(folder))) }
    }

    /** Forgets [folder]'s record, once the folder is deleted. */
    suspend fun forget(folder: String) {
        withContext(io) {
            recordFile(folder).delete()
            labels.clear(folder)
        }
    }

    /** The hashes of the files in [dir] that a record holds. Blocking: call it off the main thread. */
    fun hashesOf(dir: File): Map<String, String> = FolderHashes.of(dir, excluded)

    /** [folder]'s record, or null when it has none (or it can't be read). Blocking: call it off the main thread. */
    fun recorded(folder: String): Map<String, String>? = read(folder)

    /** The version [folder] was updated to from the script's own menu ([VersionLabels]). Blocking. */
    fun label(folder: String): String? = labels.read(folder)

    /** The SHA-256 of the file list [folder]'s last rejected self-update had ([VersionLabels.rejectedList]). Blocking. */
    fun rejectedList(folder: String): String? = labels.rejectedList(folder)

    /** Remembers that [folder]'s update with the file list whose SHA-256 is [listSha256] was rejected. Blocking. */
    fun rememberRejected(folder: String, listSha256: String) = labels.rememberRejected(folder, listSha256)

    /**
     * Records [hashes] for [folder] after the script updated it to [version] from its own menu and every file matched
     * the official release ([SelfUpdateCheck]). Blocking: call it off the main thread.
     */
    fun acceptUpdate(folder: String, hashes: Map<String, String>, version: String) {
        write(folder, hashes)
        labels.write(folder, version)
    }

    /**
     * Records [hashes] for [folder], replacing any record it had: written next to its final name and renamed into
     * place, so a check never reads half a record. The folder then holds the version it was installed as, so its
     * [label] goes. Blocking: call it off the main thread.
     */
    fun write(folder: String, hashes: Map<String, String>) {
        labels.clear(folder)
        recordsDir.mkdirs()
        val file = recordFile(folder)
        val partial = File(recordsDir, file.name + PARTIAL_SUFFIX)
        partial.writeText(FolderHashes.encode(hashes))
        if (!partial.renameTo(file)) {
            partial.delete()
            throw IOException("cannot write $file")
        }
    }

    private fun read(folder: String): Map<String, String>? {
        val file = recordFile(folder)
        if (!file.isFile) return null
        val text = runCatching { file.readText() }.getOrElse {
            onUnreadable(file, it)
            return null
        }
        return FolderHashes.decode(text) ?: run {
            onUnreadable(file, null)
            null
        }
    }

    private fun recordFile(folder: String): File {
        require(ShellSafe.isSafeName(folder)) { "not a safe folder name: $folder" }
        return File(recordsDir, folder.lowercase() + RECORD_SUFFIX)
    }

    private companion object {
        const val RECORD_SUFFIX = ".sha256"
        const val PARTIAL_SUFFIX = ".partial"
    }
}
