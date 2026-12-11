package jr.brian.thorsm.data.snapshots

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Copies a document picked from somewhere SaveScript can't read (Drive, an SD card, another app) into
 * Download/SaveScript-export under its own name (a unique one when it's taken), so it can be imported like any other
 * export. A temp file first, then a rename, so a half copy is never listed.
 */
@Singleton
class DocumentCopier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    /** The copy of [uri], or why it failed. */
    suspend fun copy(uri: String): Result<ImportFile> = withContext(io) {
        runCatching {
            val source = Uri.parse(uri)
            val download = File(Environment.getExternalStorageDirectory(), DOWNLOAD_DIR)
            val dir = File(download, ExportFiles.FOLDER)
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("cannot make $dir")
            val name = ExportFiles.copyName(displayName(source), dir.list().orEmpty().toSet())
            val target = File(dir, name)
            val temp = File(dir, "$name$TEMP_SUFFIX")
            try {
                val input = context.contentResolver.openInputStream(source) ?: throw IOException("cannot open $uri")
                input.use { from -> temp.outputStream().use { to -> from.copyTo(to) } }
                if (!temp.renameTo(target)) throw IOException("cannot rename $temp")
            } finally {
                temp.delete()
            }
            AppLog.i(TAG) { "copied a picked document to $target" }
            ImportFile(name, "${VersionFolders.SHELL_DOWNLOAD}/${dir.name}/$name", target.length(), target.lastModified(), inExportFolder = true)
        }.onFailure { e -> AppLog.w(TAG, e) { "cannot copy the picked document" } }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private companion object {
        const val TAG = "DocumentCopier"
        const val DOWNLOAD_DIR = "Download"
        const val TEMP_SUFFIX = ".tmp"
    }
}
