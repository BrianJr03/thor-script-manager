package jr.brian.thorsm.data.root

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Suspending wrapper around [VendorRootShell]. Binder calls block, so they run on the IO dispatcher.
 *
 * PServerBinder limits, measured on a Thor: it returns only the first line of stdout, cut at 64 KiB, and a command
 * much over 256 characters returns nothing. [execLines] and [readFile] join output into one line with a record
 * separator and read files in chunks; a long command is written to a script in the app's files and run from there.
 */
@Singleton
class RootShell @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : RootCommands {

    override suspend fun isAvailable(): Boolean = withContext(io) { VendorRootShell.isAvailable() }

    val lastError: String? get() = VendorRootShell.lastError

    /** Runs [command] as root and returns the first line of its stdout. */
    override suspend fun exec(command: String): Result<String> = withContext(io) {
        val line = if (command.length <= MAX_INLINE) command else "sh ${scriptFor(command).absolutePath}"
        VendorRootShell.exec(line, wait = true)?.let { Result.success(it) }
            ?: Result.failure(RootUnavailableException(VendorRootShell.lastError))
    }

    /**
     * A script file holding [command], named by the SHA-256 of its text ([scriptName]), so repeated commands (the state
     * probe) reuse it and two different commands, from any profile, never share a file. A new file is written next to
     * its final name and renamed into place, so a command running in parallel never reads half a script.
     */
    private fun scriptFor(command: String): File {
        val dir = File(context.filesDir, SCRIPT_DIR).apply { mkdirs() }
        val file = File(dir, scriptName(command))
        if (!file.isFile || file.readText() != command) {
            val partial = File.createTempFile(file.name, PARTIAL_SUFFIX, dir)
            partial.writeText(command)
            if (!partial.renameTo(file)) {
                partial.delete()
                // Another call wrote the same name first; its content is the same command.
                if (!file.isFile) throw IOException("cannot write $file")
            }
        }
        return file
    }

    /** Runs [command] and returns all of its stdout lines (up to 64 KiB in total). */
    suspend fun execLines(command: String): Result<List<String>> =
        exec("{ $command ; } 2>/dev/null | tr '\\n' '\\$SEPARATOR_OCTAL'").map { out ->
            out.split(SEPARATOR).dropLastWhile { it.isEmpty() }
        }

    /** Reads a whole text file as root, in chunks small enough for one reply each. */
    override suspend fun readFile(path: String): Result<String> {
        val quoted = ShellSafe.quote(path)
        val size = exec("wc -c < $quoted 2>/dev/null").getOrElse { return Result.failure(it) }.trim().toLongOrNull()
            ?: return Result.success("")
        val text = StringBuilder()
        var offset = 0L
        while (offset < size) {
            val chunk = exec(
                "tail -c +${offset + 1} $quoted | head -c $CHUNK_BYTES | tr '\\n' '\\$SEPARATOR_OCTAL'",
            ).getOrElse { return Result.failure(it) }
            if (chunk.isEmpty()) break
            text.append(chunk.replace(SEPARATOR, '\n'))
            offset += CHUNK_BYTES
        }
        return Result.success(text.toString())
    }

    companion object {
        private const val SCRIPT_SUFFIX = ".sh"
        private const val PARTIAL_SUFFIX = ".partial"
        private const val SHA_256 = "SHA-256"

        /** The file name for [command]'s script: the hex SHA-256 of its UTF-8 text. */
        fun scriptName(command: String): String =
            MessageDigest.getInstance(SHA_256).digest(command.toByteArray()).joinToString("") { "%02x".format(it) } +
                SCRIPT_SUFFIX

        /** Commands up to this length go to PServerBinder as they are; longer ones run from a script file. */
        private const val MAX_INLINE = 240
        private const val SCRIPT_DIR = "root"

        /** ASCII record separator: never in the script's files or logs. */
        private const val SEPARATOR = '\u001e'
        private const val SEPARATOR_OCTAL = "036"
        /** Below PServerBinder's 65535-character reply for the script's ASCII logs. */
        private const val CHUNK_BYTES = 60_000L
    }
}

class RootUnavailableException(reason: String?) : Exception(reason ?: "PServerBinder is not available")
