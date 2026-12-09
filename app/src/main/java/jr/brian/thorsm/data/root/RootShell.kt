package jr.brian.thorsm.data.root

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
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
) {

    suspend fun isAvailable(): Boolean = withContext(io) { VendorRootShell.isAvailable() }

    val lastError: String? get() = VendorRootShell.lastError

    /** Runs [command] as root and returns the first line of its stdout. */
    suspend fun exec(command: String): Result<String> = withContext(io) {
        val line = if (command.length <= MAX_INLINE) command else "sh ${scriptFor(command).absolutePath}"
        VendorRootShell.exec(line, wait = true)?.let { Result.success(it) }
            ?: Result.failure(RootUnavailableException(VendorRootShell.lastError))
    }

    /** A script file holding [command], named by its hash so repeated commands (the state probe) reuse it. */
    private fun scriptFor(command: String): File {
        val file = File(context.filesDir, "$SCRIPT_DIR/${Integer.toHexString(command.hashCode())}.sh")
        if (!file.isFile || file.readText() != command) {
            file.parentFile?.mkdirs()
            file.writeText(command)
        }
        return file
    }

    /** Runs [command] and returns all of its stdout lines (up to 64 KiB in total). */
    suspend fun execLines(command: String): Result<List<String>> =
        exec("{ $command ; } 2>/dev/null | tr '\\n' '\\$SEPARATOR_OCTAL'").map { out ->
            out.split(SEPARATOR).dropLastWhile { it.isEmpty() }
        }

    /** Reads a whole text file as root, in chunks small enough for one reply each. */
    suspend fun readFile(path: String): Result<String> {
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

    private companion object {
        /** Commands up to this length go to PServerBinder as they are; longer ones run from a script file. */
        const val MAX_INLINE = 240
        const val SCRIPT_DIR = "root"

        /** ASCII record separator: never in the script's files or logs. */
        const val SEPARATOR = '\u001e'
        const val SEPARATOR_OCTAL = "036"
        /** Below PServerBinder's 65535-character reply for the script's ASCII logs. */
        const val CHUNK_BYTES = 60_000L
    }
}

class RootUnavailableException(reason: String?) : Exception(reason ?: "PServerBinder is not available")
