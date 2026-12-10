package jr.brian.thorsm.ui

import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.settings.StartMode
import jr.brian.thorsm.domain.StartModes

/**
 * Which of a profile's commands show as buttons, and in what order. Start comes first, then stops, then the other
 * commands a user runs (one-shots, the report, on/off toggles), each group in the profile's own order. A script with
 * several modes shows one Start, the one for the [StartMode] picked in Settings. Uninstall has its own section, and
 * list, configure and restore commands are run by the screens that need them, so none of those are buttons here.
 */
object CommandPlacement {
    /** Big buttons on the panel before the rest go under More…: a 2x2 grid. */
    const val PANEL_SLOTS = 4

    /**
     * Active's controls. The report is left out when Tools' report card runs it, and of a pair of on/off toggles only
     * the one that flips the current setting shows ([autostartOn] null counts as off).
     */
    fun active(profile: ScriptProfile, autostartOn: Boolean?, startMode: StartMode = StartMode.PLUS): List<ScriptCommandSpec> {
        val reportInTools = profile.capabilities.report
        return buttons(profile, startMode).filter { command ->
            when (command.kind) {
                CommandKind.REPORT -> !reportInTools
                CommandKind.TOGGLE -> command.turnsOn == null || command.turnsOn == (autostartOn != true)
                else -> true
            }
        }
    }

    /** The panel's commands: everything [active] can show but the toggles, which stay on the top screen. */
    fun panel(profile: ScriptProfile, startMode: StartMode = StartMode.PLUS): List<ScriptCommandSpec> =
        buttons(profile, startMode).filter { it.kind != CommandKind.TOGGLE }

    /** [commands] as the panel lays them out: all of them as big buttons when they fit, else 3 and a More… button. */
    fun panelGrid(commands: List<ScriptCommandSpec>): PanelGrid =
        if (commands.size <= PANEL_SLOTS) {
            PanelGrid(commands, more = emptyList())
        } else {
            PanelGrid(commands.take(PANEL_SLOTS - 1), more = commands.drop(PANEL_SLOTS - 1))
        }

    private fun buttons(profile: ScriptProfile, startMode: StartMode): List<ScriptCommandSpec> {
        val start = StartModes.start(profile, startMode)
        val shown = profile.commands.filter {
            it.kind in BUTTON_KINDS && it.id != AynRamScriptCommands.UNINSTALL.id && (!it.isStart || it == start)
        }
        return shown.sortedBy { GROUP_ORDER.indexOf(group(it.kind)) }
    }

    private fun group(kind: CommandKind): CommandKind = if (kind == CommandKind.START || kind == CommandKind.STOP) kind else CommandKind.ONESHOT

    private val BUTTON_KINDS = setOf(CommandKind.START, CommandKind.STOP, CommandKind.ONESHOT, CommandKind.REPORT, CommandKind.TOGGLE)

    /** Starts, stops, then everything else (stable sort keeps the profile's order inside each group). */
    private val GROUP_ORDER = listOf(CommandKind.START, CommandKind.STOP, CommandKind.ONESHOT)
}

/** The panel's big [buttons] and the commands under More… ([more], empty when everything fits). */
data class PanelGrid(val buttons: List<ScriptCommandSpec>, val more: List<ScriptCommandSpec>)
