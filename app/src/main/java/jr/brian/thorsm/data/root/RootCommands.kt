package jr.brian.thorsm.data.root

/** What the script repositories ask of the root shell ([RootShell]); a test passes its own. */
interface RootCommands {
    suspend fun isAvailable(): Boolean

    /** Runs [command] as root and returns the first line of its stdout. */
    suspend fun exec(command: String): Result<String>

    /** Reads a whole text file as root. */
    suspend fun readFile(path: String): Result<String>
}
