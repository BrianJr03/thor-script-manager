package jr.brian.thorsm.domain

import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipMenuTest {
    private val skip = requireNotNull(AynRamScriptProfile.windowSkip)

    @Test
    fun `AynRamScript skips its window with nowindow or WINDOW=off`() {
        assertEquals("nowindow", skip.arg)
        assertEquals("WINDOW", skip.confKey)
        assertEquals("off", skip.confOff)
    }

    @Test
    fun `a control script that names nowindow as a word takes it`() {
        assertTrue(SkipMenu.supported(skip, "#   start [plus] [nowindow]\n"))
        assertTrue(SkipMenu.supported(skip, "case \$arg in nowindow) nowindow=1 ;; esac"))
        assertFalse(SkipMenu.supported(skip, "#   start [plus]\n"))
        assertFalse(SkipMenu.supported(skip, "nowindows=1"))
        assertFalse(SkipMenu.supported(skip, null))
    }

    @Test
    fun `only a start gets the argument, and only when on and supported`() {
        val start = AynRamScriptCommands.START_PLUS
        assertEquals(listOf("nowindow"), SkipMenu.extraArgs(skip, start, on = true, supports = true))
        assertEquals(listOf("nowindow"), SkipMenu.extraArgs(skip, AynRamScriptCommands.START, on = true, supports = true))
        assertEquals(emptyList<String>(), SkipMenu.extraArgs(skip, start, on = false, supports = true))
        assertEquals(emptyList<String>(), SkipMenu.extraArgs(skip, start, on = true, supports = false))
        assertEquals(emptyList<String>(), SkipMenu.extraArgs(null, start, on = true, supports = true))
        AynRamScriptProfile.commands.filterNot { it.isStart }.forEach { command ->
            assertEquals(command.id, emptyList<String>(), SkipMenu.extraArgs(skip, command, on = true, supports = true))
        }
    }

    @Test
    fun `WINDOW=off in the settings file turns the window off, the way the script reads it`() {
        assertTrue(SkipMenu.offInSettings(skip, "APPS=a.b\nWINDOW=off\n"))
        assertTrue(SkipMenu.offInSettings(skip, "WINDOW = off # no menu\n"))
        assertTrue(SkipMenu.offInSettings(skip, "WINDOW=on\nWINDOW=off\n"))
        assertFalse(SkipMenu.offInSettings(skip, "WINDOW=off\nWINDOW=on\n"))
        assertFalse(SkipMenu.offInSettings(skip, "#WINDOW=off\n"))
        assertFalse(SkipMenu.offInSettings(skip, null))
        assertFalse(SkipMenu.offInSettings(null, "WINDOW=off\n"))
    }
}
