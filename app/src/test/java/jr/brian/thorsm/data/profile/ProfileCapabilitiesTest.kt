package jr.brian.thorsm.data.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileCapabilitiesTest {
    @Test
    fun `AynRamScript supports everything the screens show`() {
        val caps = AynRamScriptProfile.capabilities
        assertEquals(
            ProfileCapabilities(
                watchedApps = true,
                watchedEmulators = false,
                games = false,
                liveMemory = true,
                modes = true,
                performanceLog = true,
                processStats = true,
                report = true,
                snapshots = false,
                uninstall = true,
            ),
            caps,
        )
        assertTrue(caps.tools)
        assertTrue(caps.performance)
    }

    @Test
    fun `a script without the files or commands gets none of the RAM-only parts`() {
        val caps = TestProfiles.OTHER.capabilities
        assertFalse(caps.watchedApps)
        assertFalse(caps.watchedEmulators)
        assertFalse(caps.games)
        assertFalse(caps.liveMemory)
        assertFalse(caps.modes)
        assertFalse(caps.performanceLog)
        assertFalse(caps.report)
        assertFalse(caps.snapshots)
        assertFalse(caps.uninstall)
        assertFalse(caps.tools)
        // Its pid file and command line still tell its process, so Performance shows its live use.
        assertTrue(caps.processStats)
        assertTrue(caps.performance)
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
        assertFalse(ayn.copy(runtime = ayn.runtime.copy(pidFile = null)).capabilities.processStats)
        assertFalse(ayn.copy(runtime = ayn.runtime.copy(cmdlineMatch = null)).capabilities.processStats)
        // Without a log or a process to read, Performance has nothing.
        assertFalse(ayn.copy(runtime = ayn.runtime.copy(logFile = null, pidFile = null)).capabilities.performance)
        assertFalse(ayn.copy(reportFile = null).capabilities.report)
        assertFalse(ayn.copy(commands = ayn.commands - AynRamScriptCommands.UNINSTALL).capabilities.uninstall)
        // Report alone still gives Tools something to show.
        assertTrue(ayn.copy(appsListFile = null).capabilities.tools)
    }

    @Test
    fun `watched emulators follow the watch list, never the profile id`() {
        val spec = WatchListSpec(enabledKey = "ENABLED", itemPrefix = "EMU_", emptyMeansAll = true)
        assertTrue(SaveScriptProfile.capabilities.watchedEmulators)
        assertFalse(SaveScriptProfile.copy(watchList = null).capabilities.watchedEmulators)
        // Nowhere to write the list.
        assertFalse(SaveScriptProfile.copy(config = null).capabilities.watchedEmulators)
        // Any profile with a watch list gets it, and it alone gives Tools something to show.
        val other = TestProfiles.OTHER.copy(watchList = spec)
        assertTrue(other.capabilities.watchedEmulators)
        assertTrue(other.capabilities.tools)
        // AynRamScript's watched apps don't depend on it.
        assertTrue(AynRamScriptProfile.copy(watchList = spec).capabilities.watchedApps)
        assertTrue(SaveScriptProfile.copy(reportFile = null).capabilities.tools)
    }

    @Test
    fun `a watch list's keys must be plain config keys`() {
        val bad = listOf(
            WatchListSpec(enabledKey = "ENABLED;reboot", itemPrefix = "EMU_", emptyMeansAll = true),
            WatchListSpec(enabledKey = "ENABLED", itemPrefix = "EMU.*", emptyMeansAll = true),
            WatchListSpec(enabledKey = "", itemPrefix = "EMU_", emptyMeansAll = true),
        )
        bad.forEach { assertTrue(it.toString(), ProfileValidator.problems(SaveScriptProfile.copy(watchList = it)).isNotEmpty()) }
    }

    @Test
    fun `choosing games needs the games spec, its list command and a watch list`() {
        val save = SaveScriptProfile
        assertTrue(save.capabilities.games)
        assertSame(SaveScriptCommands.GAMES, save.gamesCommand(requireNotNull(save.games)))
        assertFalse(save.copy(games = null).capabilities.games)
        assertFalse(save.copy(watchList = null).capabilities.games)
        assertFalse(save.copy(config = null).capabilities.games)
        assertFalse(save.copy(commands = save.commands - SaveScriptCommands.GAMES).capabilities.games)
        // A command by that id that isn't a list with an output file doesn't count.
        val noFile = save.commands.map { if (it == SaveScriptCommands.GAMES) it.copy(outputFile = null) else it }
        assertFalse(save.copy(commands = noFile).capabilities.games)
        assertTrue(ProfileValidator.problems(save.copy(commands = noFile)).isNotEmpty())
        assertTrue(ProfileValidator.problems(save.copy(watchList = null)).isNotEmpty())
    }

    @Test
    fun `games keys and output files must be safe`() {
        val save = SaveScriptProfile
        val spec = requireNotNull(save.games)
        listOf(spec.copy(keyPrefix = "GAMES;"), spec.copy(keyPrefix = ""), spec.copy(sharedKey = "a|b"), spec.copy(sharedKey = ""))
            .forEach { assertTrue(it.toString(), ProfileValidator.problems(save.copy(games = it)).isNotEmpty()) }
        val unsafe = save.commands.map { if (it == SaveScriptCommands.GAMES) it.copy(outputFile = "../games.txt") else it }
        assertTrue(ProfileValidator.problems(save.copy(commands = unsafe)).isNotEmpty())
    }
}
