package jr.brian.thorsm.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Stop
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.settings.StartMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandPlacementTest {

    private fun spec(id: String, kind: CommandKind, turnsOn: Boolean? = null) =
        ScriptCommandSpec(id, id.lowercase(), listOf("${id.lowercase()}.sh"), kind, turnsOn = turnsOn)

    private val backup = spec("BACKUP", CommandKind.ONESHOT)
    private val prune = spec("PRUNE", CommandKind.ONESHOT)
    private val report = spec("REPORT", CommandKind.REPORT)
    private val configure = spec("CONFIGURE", CommandKind.CONFIGURE)
    private val restore = spec("RESTORE", CommandKind.RESTORE)
    private val list = spec("LIST", CommandKind.LIST)
    private val syncOn = spec("SYNC_ON", CommandKind.TOGGLE, turnsOn = true)
    private val syncOff = spec("SYNC_OFF", CommandKind.TOGGLE, turnsOn = false)

    /** A made-up script with more commands than the panel's grid holds, listed out of order on purpose. */
    private val many = TestProfiles.OTHER.copy(
        commands = listOf(
            backup, TestProfiles.OTHER_STOP, configure, report, TestProfiles.OTHER_START, restore, prune, list, syncOn,
            syncOff, AynRamScriptCommands.UNINSTALL,
        ),
    )

    @Test
    fun `AynRamScript's Active controls are pinned`() {
        val base = listOf(AynRamScriptCommands.START_PLUS, AynRamScriptCommands.STOP)
        assertEquals(base + AynRamScriptCommands.AUTOSTART_OFF, CommandPlacement.active(AynRamScriptProfile, autostartOn = true))
        assertEquals(base + AynRamScriptCommands.AUTOSTART_ON, CommandPlacement.active(AynRamScriptProfile, autostartOn = false))
        assertEquals(base + AynRamScriptCommands.AUTOSTART_ON, CommandPlacement.active(AynRamScriptProfile, autostartOn = null))
    }

    @Test
    fun `AynRamScript shows one Start, in the chosen mode`() {
        assertEquals(
            listOf(AynRamScriptCommands.START, AynRamScriptCommands.STOP, AynRamScriptCommands.AUTOSTART_ON),
            CommandPlacement.active(AynRamScriptProfile, autostartOn = false, StartMode.BASIC),
        )
        assertEquals(
            listOf(AynRamScriptCommands.START, AynRamScriptCommands.STOP, AynRamScriptCommands.REPORT),
            CommandPlacement.panel(AynRamScriptProfile, StartMode.BASIC),
        )
        StartMode.entries.forEach { mode ->
            assertEquals(1, CommandPlacement.active(AynRamScriptProfile, autostartOn = null, mode).count { it.isStart })
            assertEquals(1, CommandPlacement.panel(AynRamScriptProfile, mode).count { it.isStart })
        }
    }

    @Test
    fun `AynRamScript's panel is Start, Stop and Report with no More`() {
        val grid = CommandPlacement.panelGrid(CommandPlacement.panel(AynRamScriptProfile))
        assertEquals(listOf(AynRamScriptCommands.START_PLUS, AynRamScriptCommands.STOP, AynRamScriptCommands.REPORT), grid.buttons)
        assertTrue(grid.more.isEmpty())
    }

    @Test
    fun `every start's button says Start, while its result keeps the mode`() {
        assertEquals(UiText.Res(R.string.command_start), commandButtonLabel(AynRamScriptCommands.START_PLUS))
        assertEquals(UiText.Res(R.string.command_start), commandButtonLabel(AynRamScriptCommands.START))
        assertEquals(UiText.Res(R.string.command_stop), commandButtonLabel(AynRamScriptCommands.STOP))
        assertEquals(UiText.Res(R.string.command_start_plus), commandLabel(AynRamScriptCommands.START_PLUS))
    }

    @Test
    fun `starts come first, then stops, then the rest in the profile's order`() {
        assertEquals(
            listOf(TestProfiles.OTHER_START, TestProfiles.OTHER_STOP, backup, prune),
            CommandPlacement.panel(many).filter { it.kind != CommandKind.REPORT },
        )
        assertEquals(listOf(TestProfiles.OTHER_START, TestProfiles.OTHER_STOP, backup, report, prune), CommandPlacement.panel(many))
    }

    @Test
    fun `past four commands the panel shows three and More holds the rest`() {
        val grid = CommandPlacement.panelGrid(CommandPlacement.panel(many))
        assertEquals(listOf(TestProfiles.OTHER_START, TestProfiles.OTHER_STOP, backup), grid.buttons)
        assertEquals(listOf(report, prune), grid.more)
    }

    @Test
    fun `uninstall, list, configure and restore are never buttons`() {
        val hidden = setOf(AynRamScriptCommands.UNINSTALL, list, configure, restore)
        assertTrue(CommandPlacement.panel(many).none { it in hidden })
        assertTrue(CommandPlacement.active(many, autostartOn = null).none { it in hidden })
    }

    @Test
    fun `Active shows the report when Tools can't, and one toggle of the pair`() {
        // OTHER has no report file, so Tools has no report card.
        assertEquals(
            listOf(TestProfiles.OTHER_START, TestProfiles.OTHER_STOP, backup, report, prune, syncOff),
            CommandPlacement.active(many, autostartOn = true),
        )
        assertEquals(syncOn, CommandPlacement.active(many, autostartOn = false).last())
    }

    @Test
    fun `a command with no label of its own gets one for its kind`() {
        val expected = mapOf(
            spec("X_START", CommandKind.START) to R.string.command_start,
            spec("X_STOP", CommandKind.STOP) to R.string.command_stop,
            spec("X_REPORT", CommandKind.REPORT) to R.string.command_report,
            spec("X_RUN", CommandKind.ONESHOT) to R.string.command_kind_run,
            spec("X_CONFIGURE", CommandKind.CONFIGURE) to R.string.command_kind_configure,
            spec("X_RESTORE", CommandKind.RESTORE) to R.string.command_kind_restore,
            spec("X_LIST", CommandKind.LIST) to R.string.command_kind_list,
            spec("X_ON", CommandKind.TOGGLE, turnsOn = true) to R.string.command_kind_turn_on,
            spec("X_OFF", CommandKind.TOGGLE, turnsOn = false) to R.string.command_kind_turn_off,
            spec("X_TOGGLE", CommandKind.TOGGLE) to R.string.command_kind_toggle,
        )
        expected.forEach { (command, label) -> assertEquals(command.id, UiText.Res(label), commandLabel(command)) }
    }

    @Test
    fun `built-in commands keep their own labels`() {
        assertEquals(UiText.Res(R.string.command_start_plus), commandLabel(AynRamScriptCommands.START_PLUS))
        assertEquals(UiText.Res(R.string.command_autostart_off), commandLabel(AynRamScriptCommands.AUTOSTART_OFF))
        assertEquals(UiText.Res(R.string.command_uninstall), commandLabel(AynRamScriptCommands.UNINSTALL))
        assertEquals(UiText.Res(R.string.command_backup), commandLabel(SaveScriptCommands.BACKUP_NOW))
    }

    @Test
    fun `SaveScript's backup has its own icon, other one-shot commands still have none`() {
        assertEquals(Icons.Filled.SaveAlt, commandIcon(SaveScriptCommands.BACKUP_NOW))
        assertNull(commandIcon(spec("X_RUN", CommandKind.ONESHOT)))
        assertNull(commandIcon(AynRamScriptCommands.APPS))
        assertEquals(Icons.Filled.Stop, commandIcon(SaveScriptCommands.STOP))
    }
}
