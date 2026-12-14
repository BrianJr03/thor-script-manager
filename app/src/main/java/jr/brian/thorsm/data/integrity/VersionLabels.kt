package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.core.ShellSafe
import java.io.File

/**
 * The version a version folder holds now when the script updated it from its own menu and ThorSM accepted the update
 * ([SelfUpdateCheck]): the folder keeps its name (`9.1-auto`), since renaming it would break the script's own paths and
 * the Thor's shared storage refuses directory renames from apps. One small file per folder next to its record in
 * [recordsDir], gone again when the folder is reinstalled, trusted again or deleted. Blocking: call it off the main
 * thread.
 */
class VersionLabels(private val recordsDir: File) {
    /** The version [folder] was updated to, or null when it holds the version it was installed as. */
    fun read(folder: String): String? {
        val file = fileOf(folder) ?: return null
        if (!file.isFile) return null
        return runCatching { file.readText().trim() }.getOrNull()?.takeIf(ShellSafe::isSafeName)
    }

    fun write(folder: String, version: String) {
        require(ShellSafe.isSafeName(version)) { "not a safe version: $version" }
        val file = requireNotNull(fileOf(folder)) { "not a safe folder name: $folder" }
        recordsDir.mkdirs()
        file.writeText(version)
    }

    /**
     * The SHA-256 of the file list an update of [folder] was last rejected with, so the same list isn't fetched from
     * GitHub again on every command; null when none was.
     */
    fun rejectedList(folder: String): String? {
        val file = fileOf(folder, REJECTED_SUFFIX) ?: return null
        if (!file.isFile) return null
        return runCatching { file.readText().trim() }.getOrNull()
    }

    fun rememberRejected(folder: String, listSha256: String) {
        val file = requireNotNull(fileOf(folder, REJECTED_SUFFIX)) { "not a safe folder name: $folder" }
        recordsDir.mkdirs()
        file.writeText(listSha256)
    }

    /** Forgets [folder]'s label and any rejected update. */
    fun clear(folder: String) {
        fileOf(folder)?.delete()
        fileOf(folder, REJECTED_SUFFIX)?.delete()
    }

    private fun fileOf(folder: String, suffix: String = LABEL_SUFFIX): File? =
        if (ShellSafe.isSafeName(folder)) File(recordsDir, folder.lowercase() + suffix) else null

    private companion object {
        const val LABEL_SUFFIX = ".version"
        const val REJECTED_SUFFIX = ".rejected"
    }
}
