package jr.brian.thorsm.data.root

import jr.brian.thorsm.data.install.FolderLock
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import java.io.File

/**
 * A root shell that plays AynRamScript 9.4's folder lock on real temporary folders, and records every call. [lock]
 * makes a folder and its files read-only the way `start ... lock` does (dropcache.conf stays writable) and writes the
 * state file; `unlock` from the installed copy makes them writable again and removes it. So a write ThorSM makes before
 * it unlocks fails for real, which is how the tests check that unlock comes first.
 *
 * Any other command that mentions `unlock` (one run from a version folder's own control script) fails the test: such a
 * file may have been changed by any app before the lock.
 */
class LockingFakeRoot(
    private val stateFile: String = STATE_FILE,
    /** False plays an unlock that runs but leaves the folder locked. */
    var unlockWorks: Boolean = true,
    var available: Boolean = true,
    /** The installed /data/local/tmp/dropcache_ctl.sh knows `unlock` (9.4 or later); false plays an older copy. */
    var installedKnowsUnlock: Boolean = true,
) : RootCommands {
    /** Every call, in order: `exec <command>` and `read <path>`. */
    val calls = mutableListOf<String>()
    private var state: String? = null
    private var locked: File? = null

    /** The commands run, without the state file reads. */
    val commands: List<String> get() = calls.filter { it.startsWith(EXEC) }.map { it.removePrefix(EXEC) }

    /** The unlocks run (only ever the installed copy's). */
    val unlocks: List<String> get() = commands.filter { it == UNLOCK_LINE }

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
        return when (command) {
            UNLOCK_LINE -> Result.success("").also { if (unlockWorks) release() }
            KNOWS_LINE -> Result.success(if (installedKnowsUnlock) KNOWS else "")
            else -> {
                if (UNLOCK_WORD in command) throw AssertionError("unlock run from somewhere other than the installed copy: $command")
                Result.success("")
            }
        }
    }

    override suspend fun readFile(path: String): Result<String> {
        calls += READ + path
        return Result.success(if (path == stateFile) state.orEmpty() else "")
    }

    companion object {
        const val STATE_FILE = "/data/local/tmp/dropcache.locked"
        const val EXEC = "exec "
        const val READ = "read "
        private val SPEC = requireNotNull(AynRamScriptProfile.lock)
        val UNLOCK_LINE = FolderLock.unlockLine(AynRamScriptProfile, SPEC)
        val KNOWS_LINE = FolderLock.knowsUnlockLine(AynRamScriptProfile, SPEC)
        private const val KNOWS = "yes"
        private const val UNLOCK_WORD = "unlock"
        private const val OWNER = "1023:1023"
        private const val DIR_MODE = "2770"
        private const val FILE_MODE = "660"
        private const val CONF = "dropcache.conf"
    }
}
