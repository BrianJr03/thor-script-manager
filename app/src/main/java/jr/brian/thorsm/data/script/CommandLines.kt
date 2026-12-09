package jr.brian.thorsm.data.script

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile

/** The root shell lines that run a profile's commands. */
object CommandLines {
    private const val DETACHED_SUFFIX = " > /dev/null 2>&1 &"

    /** Runs [command] with the profile's entry script in [shellFolder]: `sh '<folder>/<entry>' <args>`. */
    fun shellLine(profile: ScriptProfile, command: ScriptCommandSpec, shellFolder: String): String =
        "sh ${ShellSafe.quote("$shellFolder/${profile.entry}")} ${command.args}"

    /** [shellLine] in the background, so the root shell answers at once instead of waiting for the script. */
    fun detachedShellLine(profile: ScriptProfile, command: ScriptCommandSpec, shellFolder: String): String =
        shellLine(profile, command, shellFolder) + DETACHED_SUFFIX
}
