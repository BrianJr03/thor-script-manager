package jr.brian.thorsm.data.apps

/** What to back up: [packageName], leaving out the game installs in its data unless [keepGameFiles]. */
data class AppBackupRequest(val packageName: String, val keepGameFiles: Boolean = false) {
    /** savescript_app_request.txt (`APP`, `GAMEFILES`); null when the package isn't valid. */
    fun requestText(): String? {
        if (!AppNames.isValidPackage(packageName)) return null
        val games = if (keepGameFiles) GAMEFILES_KEEP else GAMEFILES_SKIP
        return "APP$TAB$packageName$NEWLINE" + "GAMEFILES$TAB$games$NEWLINE"
    }

    private companion object {
        const val TAB = "\t"
        const val NEWLINE = "\n"
        const val GAMEFILES_KEEP = "keep"
        const val GAMEFILES_SKIP = "skip"
    }
}

/** Which backup to put back: [packageName]'s backup [id] (`YYYY-MM-DD_HHMMSS`). */
data class AppRestoreRequest(val packageName: String, val id: String) {
    /** savescript_app_request.txt (`APP`, `ID`); null when the package or the id isn't valid. */
    fun requestText(): String? {
        if (!AppNames.isValidPackage(packageName) || !AppNames.isValidBackupId(id)) return null
        return "APP$TAB$packageName$NEWLINE" + "ID$TAB$id$NEWLINE"
    }

    private companion object {
        const val TAB = "\t"
        const val NEWLINE = "\n"
    }
}

/**
 * One app backup from the snapshots list (`list` with no emulator): `APP <package> <id> <time> <bytes> <versionName>
 * <flags>`. [time] is seconds since 1970 (0 when unknown), [bytes] its size on disk.
 */
data class AppBackup(
    val packageName: String,
    val id: String,
    val time: Long,
    val bytes: Long,
    val versionName: String?,
    val flags: Set<AppFlag> = emptySet(),
)
