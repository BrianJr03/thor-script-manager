package jr.brian.thorsm.data.script

import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandLinesTest {
    private val profile = AynRamScriptProfile
    private val folder = "/sdcard/Download/AynRamScript/8.6-auto"

    @Test
    fun `only starts open the window, and only when the folder ships it`() {
        assertTrue(AynRamScriptCommands.START_PLUS.opensWindow(folderHasWindowFile = true))
        assertTrue(AynRamScriptCommands.START.opensWindow(folderHasWindowFile = true))
        assertFalse(AynRamScriptCommands.START_PLUS.opensWindow(folderHasWindowFile = false))
        profile.commands.filterNot { it.isStart }.forEach { command ->
            assertFalse(command.id, command.opensWindow(folderHasWindowFile = true))
        }
    }

    @Test
    fun `detached line runs the same command in the background with no output`() {
        assertEquals(
            "AYNRAM_NEWEST=1 sh '$folder/dropcache_ctl.sh' start plus > /dev/null 2>&1 &",
            CommandLines.detachedShellLine(profile, AynRamScriptCommands.START_PLUS, folder),
        )
        assertEquals(
            CommandLines.shellLine(profile, AynRamScriptCommands.START, folder) + " > /dev/null 2>&1 &",
            CommandLines.detachedShellLine(profile, AynRamScriptCommands.START, folder),
        )
    }

    @Test
    fun `detached line takes extra arguments too`() {
        assertEquals(
            "AYNRAM_NEWEST=1 sh '$folder/dropcache_ctl.sh' start plus lock > /dev/null 2>&1 &",
            CommandLines.detachedShellLine(profile, AynRamScriptCommands.START_PLUS, folder, listOf("lock")),
        )
    }

    @Test
    fun `the script path is quoted, the arguments are not`() {
        assertEquals(
            "sh '/sdcard/it'\\''s here/dropcache_ctl.sh' autostart off",
            CommandLines.shellLine(profile, AynRamScriptCommands.AUTOSTART_OFF, "/sdcard/it's here"),
        )
    }

    @Test
    fun `a start that skips the window opens none`() {
        assertFalse(AynRamScriptCommands.START_PLUS.opensWindow(folderHasWindowFile = true, skipsWindow = true))
    }

    @Test
    fun `extra arguments go after the command's own, unquoted`() {
        assertEquals(
            "AYNRAM_NEWEST=1 sh '$folder/dropcache_ctl.sh' start plus nowindow",
            CommandLines.shellLine(profile, AynRamScriptCommands.START_PLUS, folder, listOf("nowindow")),
        )
        assertEquals(
            "AYNRAM_NEWEST=1 sh '$folder/dropcache_ctl.sh' start nowindow",
            CommandLines.shellLine(profile, AynRamScriptCommands.START, folder, listOf("nowindow")),
        )
        assertEquals(
            "AYNRAM_NEWEST=1 sh '$folder/dropcache_ctl.sh' start plus nowindow lock",
            CommandLines.shellLine(profile, AynRamScriptCommands.START_PLUS, folder, listOf("nowindow", "lock")),
        )
    }

    @Test
    fun `only starts get the start settings`() {
        profile.commands.forEach { command ->
            val line = CommandLines.shellLine(profile, command, folder)
            assertEquals(command.id, command.isStart, line.startsWith("AYNRAM_NEWEST=1 sh "))
            if (!command.isStart) assertTrue(command.id, line.startsWith("sh "))
        }
    }

    @Test
    fun `SaveScript lines get no settings`() {
        SaveScriptProfile.commands.forEach { command ->
            assertTrue(command.id, CommandLines.shellLine(SaveScriptProfile, command, folder).startsWith("sh "))
        }
    }

    @Test
    fun `an unsafe start setting is refused`() {
        val bad = profile.copy(startEnv = listOf("AYNRAM_NEWEST=1; reboot"))
        assertTrue(runCatching { CommandLines.shellLine(bad, AynRamScriptCommands.START, folder) }.isFailure)
        assertEquals("sh '$folder/dropcache_ctl.sh' stop", CommandLines.shellLine(bad, AynRamScriptCommands.STOP, folder))
    }

    @Test
    fun `an unsafe extra argument is refused`() {
        listOf("nowindow; reboot", "-rf", "", "..").forEach { arg ->
            assertTrue(arg, runCatching { CommandLines.shellLine(profile, AynRamScriptCommands.START, folder, listOf(arg)) }.isFailure)
        }
    }

    @Test
    fun `the line uses the profile's entry script`() {
        val other = profile.copy(entry = "ctl.sh")
        assertEquals("sh '$folder/ctl.sh' stop", CommandLines.shellLine(other, AynRamScriptCommands.STOP, folder))
    }

    @Test
    fun `basic start prefers the 8_6 launcher over the older one`() {
        assertEquals(listOf("dropcache_run_basic.sh", "dropcache_run.sh"), AynRamScriptCommands.START.launchers)
    }

    @Test
    fun `every launcher a command names is one the installer knows`() {
        profile.commands.flatMap { it.launchers }.forEach { assertTrue(it, it in profile.launchers) }
    }

    @Test
    fun `commands are found by id, kind, mode and toggle direction`() {
        assertEquals(AynRamScriptCommands.UNINSTALL, profile.command("UNINSTALL"))
        assertNull(profile.command("NOPE"))
        assertEquals(listOf(AynRamScriptCommands.START_PLUS, AynRamScriptCommands.START), profile.commandsOf(CommandKind.START))
        assertEquals(AynRamScriptCommands.STOP, profile.firstCommand(CommandKind.STOP))
        assertEquals(AynRamScriptCommands.REPORT, profile.firstCommand(CommandKind.REPORT))
        assertEquals(AynRamScriptCommands.APPS, profile.firstCommand(CommandKind.LIST))
        assertEquals(AynRamScriptCommands.START_PLUS, profile.startCommand(AynRamScriptCommands.MODE_PLUS))
        assertEquals(AynRamScriptCommands.START, profile.startCommand(AynRamScriptCommands.MODE_BASIC))
        assertEquals(AynRamScriptCommands.AUTOSTART_ON, profile.toggleCommand(on = true))
        assertEquals(AynRamScriptCommands.AUTOSTART_OFF, profile.toggleCommand(on = false))
        assertNull(profile.firstCommand(CommandKind.RESTORE))
    }

    @Test
    fun `ids stay the names the run history has always stored`() {
        assertEquals(
            listOf("START_PLUS", "START", "STOP", "REPORT", "APPS", "AUTOSTART_ON", "AUTOSTART_OFF", "UNINSTALL"),
            profile.commands.map { it.id },
        )
        assertEquals(profile.commands.size, profile.commands.map { it.id }.toSet().size)
    }
}
