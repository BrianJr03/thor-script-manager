package jr.brian.thorsm.domain

import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.settings.StartMode

/**
 * The one Start a script shows. A script with more than one mode (AynRamScript's plus and basic) starts in the mode the
 * user picked in Settings; any other script has a single start.
 */
object StartModes {
    /** The modes Settings offers for [profile]: empty unless it has a start for more than one of them. */
    fun choices(profile: ScriptProfile): List<StartMode> {
        if (!profile.capabilities.modes) return emptyList()
        return StartMode.entries.filter { profile.startCommand(it.key) != null }.takeIf { it.size > 1 }.orEmpty()
    }

    /** The start Start runs: [profile]'s start in [mode], else its first start. Null for a profile without a start. */
    fun start(profile: ScriptProfile, mode: StartMode): ScriptCommandSpec? =
        profile.startCommand(mode.key) ?: profile.firstCommand(CommandKind.START)

    /**
     * Any start the user presses ([command]) runs as [profile]'s Start in [mode]; every other command runs as it is.
     */
    fun resolve(profile: ScriptProfile, command: ScriptCommandSpec, mode: StartMode): ScriptCommandSpec =
        if (command.isStart) start(profile, mode) ?: command else command

    /**
     * The start to run when a version folder ships the launchers of only [present] of the profile's starts: [command]
     * when its own are there (or nothing tells which mode the folder has), else the first start whose launchers are.
     */
    fun withLaunchers(command: ScriptCommandSpec, present: List<ScriptCommandSpec>): ScriptCommandSpec {
        if (!command.isStart || command in present) return command
        return present.firstOrNull { it.isStart } ?: command
    }
}
