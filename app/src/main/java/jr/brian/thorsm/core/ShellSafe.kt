package jr.brian.thorsm.core

/**
 * Guards for text that ends up in a root shell command or a file path: release tags and asset names from GitHub, and
 * folder names found on shared storage.
 */
object ShellSafe {
    private val SAFE_NAME = Regex("[A-Za-z0-9._-]+")
    private const val CURRENT_DIR = "."
    private const val PARENT_DIR = ".."
    private const val QUOTE = "'"
    private const val ESCAPED_QUOTE = "'\\''"

    /**
     * True when [name] is one path segment made only of letters, digits, `.`, `_` and `-` (and is not `.` or `..`),
     * so it can't leave a folder, start an option, or change a shell command.
     */
    fun isSafeName(name: String): Boolean =
        SAFE_NAME.matches(name) && name != CURRENT_DIR && name != PARENT_DIR && !name.startsWith('-')

    /** [value] as one POSIX shell word: single-quoted, with each `'` written as `'\''`. */
    fun quote(value: String): String = QUOTE + value.replace(QUOTE, ESCAPED_QUOTE) + QUOTE
}
