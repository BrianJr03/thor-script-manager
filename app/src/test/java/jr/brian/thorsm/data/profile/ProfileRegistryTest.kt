package jr.brian.thorsm.data.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRegistryTest {
    private val aynramscript = AynRamScriptProfile
    private val pcSpec = requireNotNull(SaveScriptProfile.pcBackup)
    private val appSpec = requireNotNull(SaveScriptProfile.appBackups)

    private fun problems(profile: ScriptProfile) = ProfileValidator.problems(profile)

    @Test
    fun `built-in profiles are valid and SaveScript is the default`() {
        assertEquals(emptyList<String>(), ProfileValidator.problems(ProfileRegistry.BUILT_IN))
        val registry = ProfileRegistry()
        assertEquals("savescript", registry.default.id)
        assertSame(AynRamScriptProfile, registry.get("aynramscript"))
        assertNull(registry.get("nope"))
        assertNull(registry.get(null))
    }

    @Test
    fun `only AynRamScript starts with settings`() {
        assertEquals(listOf("AYNRAM_NEWEST=1"), aynramscript.startEnv)
        assertEquals(emptyList<String>(), SaveScriptProfile.startEnv)
    }

    @Test
    fun `without SaveScript the first profile is the default`() {
        assertSame(aynramscript, ProfileRegistry(listOf(aynramscript, TestProfiles.OTHER)).default)
    }

    @Test
    fun `the test profile is valid too`() {
        assertEquals(emptyList<String>(), ProfileValidator.problems(listOf(aynramscript, TestProfiles.OTHER)))
    }

    @Test
    fun `unsafe names are reported`() {
        listOf(
            aynramscript.copy(id = "a b"),
            aynramscript.copy(id = "../x"),
            aynramscript.copy(installDir = "Download/AynRamScript"),
            aynramscript.copy(installDir = ".."),
            aynramscript.copy(entry = "ctl.sh; reboot"),
            aynramscript.copy(entry = "-rf"),
            aynramscript.copy(launchers = aynramscript.launchers + "sub/run.sh"),
            aynramscript.copy(userFiles = listOf("$(id).txt")),
            aynramscript.copy(status = StatusSpec("status'.txt", StatusFormat.AYNRAMSCRIPT)),
            aynramscript.copy(legacyFolder = "A YNRAMSCRIPT"),
            aynramscript.copy(zipRoot = "AYNRAMSCRIPT"),
            aynramscript.copy(zipRoot = "../"),
            aynramscript.copy(autoVariant = "none"),
            aynramscript.copy(commands = aynramscript.commands + aynramscript.commands.first()),
            aynramscript.copy(commands = listOf(aynramscript.commands.first().copy(args = "start; reboot"))),
            aynramscript.copy(windowSkip = WindowSkip(arg = "nowindow; reboot", confKey = "WINDOW", confOff = "off")),
            aynramscript.copy(windowSkip = WindowSkip(arg = "-x", confKey = "WINDOW", confOff = "off")),
            aynramscript.copy(windowSkip = WindowSkip(arg = "nowindow", confKey = "WIN DOW", confOff = "off")),
            aynramscript.copy(windowFile = null),
            aynramscript.copy(startEnv = listOf("AYNRAM_NEWEST=1; reboot")),
            aynramscript.copy(startEnv = listOf("AYNRAM_NEWEST")),
            aynramscript.copy(startEnv = listOf("aynram_newest=1")),
            aynramscript.copy(startEnv = listOf("A=\$(id)")),
            aynramscript.copy(notification = ConfSwitch("NOTIFY=x", "off", KeyedValue("dropcache_body.sh", "NOTIFY"))),
            aynramscript.copy(notification = ConfSwitch("NOTIFY", "off; reboot", KeyedValue("dropcache_body.sh", "NOTIFY"))),
            aynramscript.copy(notification = ConfSwitch("NOTIFY", "off", KeyedValue("../body.sh", "NOTIFY"))),
            aynramscript.copy(config = null),
            aynramscript.copy(pcBackup = pcSpec.copy(sizeKey = "PC MAX")),
            aynramscript.copy(pcBackup = pcSpec.copy(steamCloudSkip = "skip; reboot")),
            aynramscript.copy(pcBackup = pcSpec.copy(since = KeyedValue("../conf", "PC_MAX_MB"))),
            aynramscript.copy(pcBackup = pcSpec.copy(sizeChoicesMb = listOf(0, 50))),
            aynramscript.copy(pcBackup = pcSpec.copy(defaultSizeMb = 75)),
            SaveScriptProfile.copy(config = null),
            SaveScriptProfile.copy(appBackups = appSpec.copy(keepKey = "APP KEEP")),
            SaveScriptProfile.copy(appBackups = appSpec.copy(keepChoices = listOf(0, 3))),
            SaveScriptProfile.copy(appBackups = appSpec.copy(keepChoices = listOf(1, 5))),
            SaveScriptProfile.copy(appBackups = appSpec.copy(defaultKeep = 0, keepChoices = listOf(0))),
        ).forEach { profile -> assertTrue(profile.toString(), problems(profile).isNotEmpty()) }
    }

    @Test
    fun `runtime paths must be absolute and plain`() {
        val runtime = aynramscript.runtime
        listOf(
            runtime.copy(dir = "data/local/tmp"),
            runtime.copy(dir = "/data/local/tmp/../../system"),
            runtime.copy(dir = "/data/local/tmp x"),
            runtime.copy(bootHook = "boot_start.sh"),
            runtime.copy(bootHook = "/data/\$(reboot)"),
            runtime.copy(pidFile = "lock/pid;reboot"),
            runtime.copy(logFile = "../log.txt"),
            runtime.copy(cmdlineMatch = "dropcache body"),
            runtime.copy(bootMatch = "x|reboot"),
            runtime.copy(version = KeyedValue("dropcache_body.sh", "VERSION=1")),
            runtime.copy(fingerprintFiles = listOf("/abs.sh")),
        ).forEach { spec -> assertTrue(spec.toString(), problems(aynramscript.copy(runtime = spec)).isNotEmpty()) }
    }

    @Test
    fun `duplicate ids are reported and the registry refuses them`() {
        assertEquals(listOf("duplicate profile id aynramscript"), ProfileValidator.problems(listOf(aynramscript, aynramscript)))
        val thrown = runCatching { ProfileRegistry(listOf(aynramscript, aynramscript)) }.exceptionOrNull()
        assertTrue(thrown is IllegalStateException)
        assertTrue(runCatching { ProfileRegistry(emptyList()) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { ProfileRegistry(listOf(aynramscript.copy(id = "a/b"))) }.exceptionOrNull() is IllegalStateException)
    }
}
