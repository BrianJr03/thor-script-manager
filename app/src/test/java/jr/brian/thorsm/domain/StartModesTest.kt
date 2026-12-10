package jr.brian.thorsm.domain

import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.settings.StartMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** AynRamScript's one Start: the mode from Settings, and the other mode when a version doesn't ship the chosen one. */
class StartModesTest {

    @Test
    fun `AynRamScript offers Plus and Basic, scripts with one mode offer nothing`() {
        assertEquals(listOf(StartMode.PLUS, StartMode.BASIC), StartModes.choices(AynRamScriptProfile))
        assertTrue(StartModes.choices(SaveScriptProfile).isEmpty())
        assertTrue(StartModes.choices(TestProfiles.OTHER).isEmpty())
        val plusOnly = AynRamScriptProfile.copy(commands = AynRamScriptProfile.commands - AynRamScriptCommands.START)
        assertTrue(StartModes.choices(plusOnly).isEmpty())
    }

    @Test
    fun `Start runs the chosen mode`() {
        assertEquals(AynRamScriptCommands.START_PLUS, StartModes.start(AynRamScriptProfile, StartMode.PLUS))
        assertEquals(AynRamScriptCommands.START, StartModes.start(AynRamScriptProfile, StartMode.BASIC))
    }

    @Test
    fun `a script without modes starts with its only start, whatever the setting`() {
        StartMode.entries.forEach { mode ->
            assertEquals(SaveScriptProfile.commands.first { it.isStart }, StartModes.start(SaveScriptProfile, mode))
        }
    }

    @Test
    fun `any start pressed runs in the chosen mode, other commands as they are`() {
        assertEquals(AynRamScriptCommands.START, StartModes.resolve(AynRamScriptProfile, AynRamScriptCommands.START_PLUS, StartMode.BASIC))
        assertEquals(AynRamScriptCommands.START_PLUS, StartModes.resolve(AynRamScriptProfile, AynRamScriptCommands.START, StartMode.PLUS))
        assertEquals(AynRamScriptCommands.STOP, StartModes.resolve(AynRamScriptProfile, AynRamScriptCommands.STOP, StartMode.BASIC))
    }

    @Test
    fun `a version without the chosen mode's launcher starts in the other mode`() {
        val plus = AynRamScriptCommands.START_PLUS
        val basic = AynRamScriptCommands.START
        assertEquals(plus, StartModes.withLaunchers(plus, listOf(plus, basic)))
        assertEquals(basic, StartModes.withLaunchers(plus, listOf(basic)))
        assertEquals(plus, StartModes.withLaunchers(basic, listOf(plus)))
    }

    @Test
    fun `with no start launcher at all, or for a command that isn't a start, nothing changes`() {
        assertEquals(AynRamScriptCommands.START_PLUS, StartModes.withLaunchers(AynRamScriptCommands.START_PLUS, emptyList()))
        assertEquals(AynRamScriptCommands.STOP, StartModes.withLaunchers(AynRamScriptCommands.STOP, listOf(AynRamScriptCommands.START)))
    }
}
