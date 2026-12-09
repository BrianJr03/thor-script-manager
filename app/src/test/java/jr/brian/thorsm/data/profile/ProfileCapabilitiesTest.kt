package jr.brian.thorsm.data.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileCapabilitiesTest {
    @Test
    fun `AynRamScript supports everything the screens show`() {
        val caps = AynRamScriptProfile.capabilities
        assertEquals(
            ProfileCapabilities(
                watchedApps = true,
                liveMemory = true,
                modes = true,
                performanceLog = true,
                report = true,
                uninstall = true,
            ),
            caps,
        )
        assertTrue(caps.tools)
    }

    @Test
    fun `a script without the files or commands gets none of the RAM-only parts`() {
        val caps = TestProfiles.OTHER.capabilities
        assertFalse(caps.watchedApps)
        assertFalse(caps.liveMemory)
        assertFalse(caps.modes)
        assertFalse(caps.performanceLog)
        assertFalse(caps.report)
        assertFalse(caps.uninstall)
        assertFalse(caps.tools)
    }

    @Test
    fun `each capability follows its own profile data`() {
        val ayn = AynRamScriptProfile
        assertFalse(ayn.copy(appsListFile = null).capabilities.watchedApps)
        assertFalse(ayn.copy(config = null).capabilities.watchedApps)
        assertFalse(ayn.copy(commands = ayn.commands - AynRamScriptCommands.APPS).capabilities.watchedApps)
        assertFalse(ayn.copy(variants = listOf(AynRamScriptVariants.AUTO)).capabilities.liveMemory)
        assertFalse(ayn.copy(runtime = ayn.runtime.copy(modeFile = null)).capabilities.modes)
        assertFalse(ayn.copy(commands = ayn.commands - AynRamScriptCommands.START).capabilities.modes)
        assertFalse(ayn.copy(runtime = ayn.runtime.copy(logFormat = null)).capabilities.performanceLog)
        assertFalse(ayn.copy(runtime = ayn.runtime.copy(logFile = null)).capabilities.performanceLog)
        assertFalse(ayn.copy(reportFile = null).capabilities.report)
        assertFalse(ayn.copy(commands = ayn.commands - AynRamScriptCommands.UNINSTALL).capabilities.uninstall)
        // Report alone still gives Tools something to show.
        assertTrue(ayn.copy(appsListFile = null).capabilities.tools)
    }
}
