package jr.brian.thorsm.data.script

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile

/** The root shell lines that run a profile's commands. */
object CommandLines {
    private const val DETACHED_SUFFIX = " > /dev/null 2>&1 &"
    private const val ARG_SEPARATOR = " "
    private const val SHELL = "sh"

    /**
     * Runs [command] with the profile's entry script in [shellFolder]: `sh '<folder>/<entry>' <args> <extraArgs>`.
     * [extraArgs] come from the profile (like `nowindow` or `lock`), never from the user, and each must be one safe word
     * ([ShellSafe.isSafeName]). A start gets the profile's `startEnv` in front (`AYNRAM_NEWEST=1 sh ...`).
     */
    fun shellLine(
        profile: ScriptProfile,
        command: ScriptCommandSpec,
        shellFolder: String,
        extraArgs: List<String> = emptyList(),
    ): String {
        extraArgs.forEach { require(ShellSafe.isSafeName(it)) { "not a safe argument: $it" } }
        val env = if (command.isStart) profile.startEnv else emptyList()
        env.forEach { require(ShellSafe.isSafeAssignment(it)) { "not a safe setting: $it" } }
        val args = (listOf(command.args) + extraArgs).joinToString(ARG_SEPARATOR)
        val run = "$SHELL ${ShellSafe.quote("$shellFolder/${profile.entry}")} $args"
        return (env + run).joinToString(ARG_SEPARATOR)
    }

    /** [shellLine] in the background, so the root shell answers at once instead of waiting for the script. */
    fun detachedShellLine(
        profile: ScriptProfile,
        command: ScriptCommandSpec,
        shellFolder: String,
        extraArgs: List<String> = emptyList(),
    ): String = shellLine(profile, command, shellFolder, extraArgs) + DETACHED_SUFFIX
}
