package jr.brian.thorsm.data.root

import java.io.File

/**
 * A root shell that plays AynRamScript 9.4's folder lock on real temporary folders, and records every call. [lock]
 * makes a folder and its files read-only the way `start ... lock` does (dropcache.conf stays writable) and writes the
 * state file; `dropcache_ctl.sh unlock` makes them writable again and removes it. So a write ThorSM makes before it
 * unlocks fails for real, which is how the tests check that unlock comes first.
 */
class LockingFakeRoot(
    private val stateFile: String = STATE_FILE,
    /** False plays an unlock that runs but leaves the folder locked. */
    var unlockWorks: Boolean = true,
    var available: Boolean = true,
) : RootCommands {
    /** Every call, in order: `exec <command>` and `read <path>`. */
    val calls = mutableListOf<String>()
    private var state: String? = null
    private var locked: File? = null

    /** The commands run, without the state file reads. */
    val commands: List<String> get() = calls.filter { it.startsWith(EXEC) }.map { it.removePrefix(EXEC) }

    /** Locks [dir], naming it [shellPath] in the state file (as the script saw it, any case or storage alias). */
    fun lock(dir: File, shellPath: String) {
        state = buildString {
            append("$OWNER $DIR_MODE $shellPath\n")
            dir.listFiles().orEmpty().filter { it.isFile }.forEach { append("$OWNER $FILE_MODE ${it.path}\n") }
        }
        locked = dir
        dir.listFiles().orEmpty().filter { it.isFile && it.name != CONF }.forEach { it.setWritable(false, false) }
        dir.setWritable(false, false)
    }

    /** Puts every locked folder back, for cleanup. */
    fun release() {
        locked?.let { dir ->
            dir.setWritable(true, false)
            dir.listFiles().orEmpty().forEach { it.setWritable(true, false) }
        }
        locked = null
        state = null
    }

    override suspend fun isAvailable(): Boolean = available

    override suspend fun exec(command: String): Result<String> {
        calls += EXEC + command
        if (command.endsWith(UNLOCK_SUFFIX) && unlockWorks) release()
        return Result.success("")
    }

    override suspend fun readFile(path: String): Result<String> {
        calls += READ + path
        return Result.success(if (path == stateFile) state.orEmpty() else "")
    }

    companion object {
        const val STATE_FILE = "/data/local/tmp/dropcache.locked"
        const val EXEC = "exec "
        const val READ = "read "
        private const val UNLOCK_SUFFIX = "dropcache_ctl.sh' unlock"
        private const val OWNER = "1023:1023"
        private const val DIR_MODE = "2770"
        private const val FILE_MODE = "660"
        private const val CONF = "dropcache.conf"
    }
}
