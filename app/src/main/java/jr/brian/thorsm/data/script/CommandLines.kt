package jr.brian.thorsm.data.script

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile

/** The root shell lines that run a profile's commands. */
object CommandLines {
    private const val DETACHED_SUFFIX = " > /dev/null 2>&1 &"
    private const val ARG_SEPARATOR = " "

    /**
     * Runs [command] with the profile's entry script in [shellFolder]: `sh '<folder>/<entry>' <args> <extraArgs>`.
     * [extraArgs] come from the profile (like `nowindow`), never from the user, and each must be one safe word
     * ([ShellSafe.isSafeName]).
     */
    fun shellLine(
        profile: ScriptProfile,
        command: ScriptCommandSpec,
        shellFolder: String,
        extraArgs: List<String> = emptyList(),
    ): String {
        extraArgs.forEach { require(ShellSafe.isSafeName(it)) { "not a safe argument: $it" } }
        val args = (listOf(command.args) + extraArgs).joinToString(ARG_SEPARATOR)
        return "sh ${ShellSafe.quote("$shellFolder/${profile.entry}")} $args"
    }

    /** [shellLine] in the background, so the root shell answers at once instead of waiting for the script. */
    fun detachedShellLine(profile: ScriptProfile, command: ScriptCommandSpec, shellFolder: String): String =
        shellLine(profile, command, shellFolder) + DETACHED_SUFFIX
}
