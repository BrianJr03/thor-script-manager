package jr.brian.thorsm.data.profile

import jr.brian.thorsm.core.ShellSafe

/**
 * One command a profile's control script takes, e.g. `start plus`. Plain data: screens pick commands by [kind] (and
 * [mode] or [turnsOn]) and map [id] to a label and icon on their side.
 *
 * [id] is stored in the run history, so it never changes once shipped. [args] go after the entry script's path.
 * [launchers] are the files to run without root, in preference order: the first one a version folder has wins.
 */
data class ScriptCommandSpec(
    val id: String,
    val args: String,
    val launchers: List<String>,
    val kind: CommandKind,
    /** For a [CommandKind.START]: the mode it starts in (`plus`, `basic`), as the script reports it. */
    val mode: String? = null,
    /** For a [CommandKind.TOGGLE]: true when it turns the setting on, false when it turns it off. */
    val turnsOn: Boolean? = null,
    /** For a [CommandKind.LIST]: the file it writes in the version folder, e.g. `savescript_games.txt`. */
    val outputFile: String? = null,
) {
    val isStart: Boolean get() = kind == CommandKind.START

    /**
     * A start opens the script's own window (the profile's `windowFile`) and waits for it whenever the version folder
     * ships that file, unless the start [skipsWindow] (the profile's `windowSkip`: an argument or a settings line).
     */
    fun opensWindow(folderHasWindowFile: Boolean, skipsWindow: Boolean = false): Boolean =
        isStart && folderHasWindowFile && !skipsWindow

    /**
     * This command with [values] after its [args], for a command that takes some (SaveScript's `restore <emu> <id>`).
     * Each value must be one safe word ([ShellSafe.isSafeName]: letters, digits, `.`, `_` and `-`, not `.`, `..` or
     * starting with `-`) and goes to the root shell single-quoted; null when there are none or one isn't safe. The id
     * stays, so labels and the run history treat it as this command.
     */
    fun withValues(values: List<String>): ScriptCommandSpec? {
        if (values.isEmpty() || values.any { !ShellSafe.isSafeName(it) }) return null
        return copy(args = (listOf(args) + values.map(ShellSafe::quote)).joinToString(ARG_SEPARATOR))
    }

    private companion object {
        const val ARG_SEPARATOR = " "
    }
}

/** What a command does, so screens can place it without knowing its id. */
enum class CommandKind {
    /** Starts the script; see [ScriptCommandSpec.mode]. */
    START,
    STOP,

    /** Runs once and finishes, like uninstall. */
    ONESHOT,

    /** Writes the profile's report file. */
    REPORT,
    CONFIGURE,

    /** Turns a setting on or off; see [ScriptCommandSpec.turnsOn]. */
    TOGGLE,
    RESTORE,

    /** Writes a list for a picker, like the installed apps. */
    LIST,
}
