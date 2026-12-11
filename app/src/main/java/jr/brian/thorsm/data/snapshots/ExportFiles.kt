package jr.brian.thorsm.data.snapshots

import java.io.File

/** An export file on shared storage that can be imported. */
data class ImportFile(
    val name: String,
    /** The path as the root shell names it (`/sdcard/Download/...`), for the import request. */
    val path: String,
    val bytes: Long,
    /** When it was last changed, in milliseconds since 1970. */
    val modifiedMs: Long,
    /** It sits in Download/SaveScript-export, where exports go, rather than straight in Download. */
    val inExportFolder: Boolean,
)

/**
 * Where exports go and where ThorSM looks for files to import: Download/SaveScript-export, then Download itself (where
 * a file sent from another device usually lands). One level each; newest first.
 */
object ExportFiles {
    const val FOLDER = "SaveScript-export"

    /** The export files in [download] (the app's view of Download), with paths under [shellDownload] for the shell. */
    fun list(download: File, shellDownload: String): List<ImportFile> {
        val exportDir = download.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(FOLDER, ignoreCase = true) }
        val inFolder = exportDir?.let { dir -> files(dir, "$shellDownload/${dir.name}", inExportFolder = true) }.orEmpty()
        val loose = files(download, shellDownload, inExportFolder = false)
        return (inFolder + loose).sortedWith(compareByDescending<ImportFile> { it.modifiedMs }.thenBy { it.name })
    }

    /**
     * The export SaveScript names [path] (`/sdcard/Download/...`, `/storage/emulated/0/...` or `/data/media/0/...`) as
     * the app reaches it, to share it; null for a path outside shared storage's Download folder or with a `..` part.
     */
    fun appFile(path: String, download: File, shellDownload: String): File? {
        if (path.split('/').any { it == PARENT_DIR }) return null
        val rest = downloadPrefixes(shellDownload).firstNotNullOfOrNull { prefix -> path.removePrefix(prefix).takeIf { it != path } }
        return rest?.trimStart('/')?.takeIf { it.isNotEmpty() }?.let { File(download, it) }
    }

    /**
     * [path] (an app path to a file in internal storage, like a picked document's) as the root shell names it under
     * [shellDownload]'s storage (`/sdcard/...`); null when it isn't in internal storage or has a `..` part.
     */
    fun shellPath(path: String, shellDownload: String): String? {
        if (path.split('/').any { it == PARENT_DIR }) return null
        val shellStorage = shellDownload.removeSuffix("/$DOWNLOAD")
        return listOf(APP_STORAGE, ROOT_STORAGE, "$shellStorage/").firstNotNullOfOrNull { prefix ->
            path.removePrefix(prefix).takeIf { it != path && it.isNotEmpty() }
        }?.let { "$shellStorage/$it" }
    }

    /**
     * A file name for a copy of [displayName] (a picked document's name) among [existing] names: the name with `/` and
     * control characters left out, always ending in `.savescript.tar` (a renamed `.tar` gets it in place of `.tar`;
     * SaveScript checks the header anyway, and only such names are listed and imported), with `-2`, `-3`... before
     * the suffix when it's taken.
     */
    fun copyName(displayName: String?, existing: Set<String>): String {
        val clean = displayName.orEmpty().filterNot { it == '/' || it.isISOControl() }.trim().trimStart('.')
        val stem = when {
            clean.endsWith(EXPORT_SUFFIX) -> clean.removeSuffix(EXPORT_SUFFIX)
            clean.endsWith(TAR_SUFFIX, ignoreCase = true) -> clean.dropLast(TAR_SUFFIX.length)
            else -> clean
        }.trim().ifEmpty { FALLBACK_NAME }
        return generateSequence(1) { it + 1 }
            .map { n -> if (n == 1) "$stem$EXPORT_SUFFIX" else "$stem-$n$EXPORT_SUFFIX" }
            .first { it !in existing }
    }

    private const val FALLBACK_NAME = "imported"
    private const val TAR_SUFFIX = ".tar"

    /** Download as the shell, the app and root's view of internal storage name it. */
    private fun downloadPrefixes(shellDownload: String): List<String> =
        listOf("$shellDownload/", "$APP_STORAGE$DOWNLOAD/", "$ROOT_STORAGE$DOWNLOAD/")

    private const val PARENT_DIR = ".."
    private const val DOWNLOAD = "Download"
    private const val APP_STORAGE = "/storage/emulated/0/"
    private const val ROOT_STORAGE = "/data/media/0/"

    private fun files(dir: File, shellDir: String, inExportFolder: Boolean): List<ImportFile> =
        dir.listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(EXPORT_SUFFIX) && isPlainName(it.name) }
            .map { ImportFile(it.name, "$shellDir/${it.name}", it.length(), it.lastModified(), inExportFolder) }

    /** No tab or line break, which the request file can't carry. */
    private fun isPlainName(name: String): Boolean = name.none { it == '\t' || it == '\n' || it == '\r' }
}
