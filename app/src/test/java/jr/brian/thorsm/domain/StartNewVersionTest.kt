package jr.brian.thorsm.domain

import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** When ThorSM says an installed version isn't running yet: after an install, and on Active and Browse. */
class StartNewVersionTest {
    private val ayn = AynRamScriptProfile
    private val save = SaveScriptProfile

    private fun version(folder: String, profile: ScriptProfile = ayn, installedAt: Long = 0): InstalledVersion {
        val (tag, pkg) = InstalledVersion.splitFolderName(folder, profile)
        return InstalledVersion(folder, tag, pkg, "/sdcard/Download/${profile.installDir}/$folder", null, emptyList(), false, installedAt)
    }

    private fun active(folder: String?, running: Boolean? = true) = ScriptSnapshot.EMPTY_ACTIVE.copy(
        activeFolder = folder,
        activeSource = if (folder == null) ActiveSource.NONE else ActiveSource.RUNNING_COPY,
        running = running,
    )

    private fun release(tag: String, prerelease: Boolean) = Release(tag, tag, Instant.parse("2026-12-01T10:00:00Z"), "", prerelease, emptyMap())

    @Test
    fun `after an install, the running version keeps running until the new one starts`() {
        val notice = StartNewVersion.afterInstall("8.6-16gb", active("8.5-16gb"), ayn)
        assertEquals(NotRunningYet("8.6-16gb", "8.5-16gb", activeRuns = true, AynRamScriptCommands.START_PLUS), notice)
        assertTrue(notice!!.keepsOldRunning)
    }

    @Test
    fun `the start offered is the profile's first start, for every script`() {
        assertEquals(AynRamScriptCommands.START_PLUS, StartNewVersion.afterInstall("8.6-auto", active(null), ayn)?.start)
        assertEquals(SaveScriptCommands.START, StartNewVersion.afterInstall("v0.1.2", active("v0.1.1"), save)?.start)
        assertEquals(TestProfiles.OTHER_START, StartNewVersion.afterInstall("2.0-all", active("1.0-all"), TestProfiles.OTHER)?.start)
    }

    @Test
    fun `after an install with nothing active, the simpler offer`() {
        val notice = StartNewVersion.afterInstall("v0.1.2", active(null, running = false), save)
        assertNull(notice?.activeFolder)
        assertFalse(notice!!.keepsOldRunning)
    }

    @Test
    fun `after an install, an older version counts too, since it still isn't the one running`() {
        assertEquals("8.4-16gb", StartNewVersion.afterInstall("8.4-16gb", active("8.6-16gb"), ayn)?.folder)
    }

    @Test
    fun `reinstalling the active version offers nothing`() {
        assertNull(StartNewVersion.afterInstall("8.6-16gb", active("8.6-16gb"), ayn))
    }

    @Test
    fun `a stopped active version doesn't keep running, but one root can't see might`() {
        assertFalse(StartNewVersion.afterInstall("8.6-16gb", active("8.5-16gb", running = false), ayn)!!.keepsOldRunning)
        assertTrue(StartNewVersion.afterInstall("8.6-16gb", active("8.5-16gb", running = null), ayn)!!.keepsOldRunning)
    }

    @Test
    fun `a profile without a start offers nothing`() {
        val noStart = TestProfiles.OTHER.copy(commands = listOf(TestProfiles.OTHER_STOP))
        assertNull(StartNewVersion.afterInstall("2.0-all", active("1.0-all"), noStart))
        assertNull(StartNewVersion.newerInstalledThanActive(listOf(version("2.0-all", noStart), version("1.0-all", noStart)), active("1.0-all"), noStart))
    }

    @Test
    fun `a newer AynRamScript version than the active one, numerically`() {
        val versions = listOf(version("8.6-16gb"), version("8.5-16gb"))
        assertEquals("8.6-16gb", StartNewVersion.newerInstalledThanActive(versions, active("8.5-16gb"), ayn)?.folder)
        val tens = listOf(version("8.10-auto"), version("8.9-auto"))
        assertEquals("8.10-auto", StartNewVersion.newerInstalledThanActive(tens, active("8.9-auto"), ayn)?.folder)
    }

    @Test
    fun `a newer SaveScript version than the active one, v-prefixed tags`() {
        val versions = listOf(version("v0.1.2", save), version("v0.1.1", save))
        val notice = StartNewVersion.newerInstalledThanActive(versions, active("v0.1.1"), save)
        assertEquals(NotRunningYet("v0.1.2", "v0.1.1", activeRuns = true, SaveScriptCommands.START), notice)
        val tens = listOf(version("v0.10.0", save), version("v0.9.0", save))
        assertEquals("v0.10.0", StartNewVersion.newerInstalledThanActive(tens, active("v0.9.0"), save)?.folder)
    }

    @Test
    fun `the newest of several newer versions`() {
        val versions = listOf(version("8.7-16gb"), version("8.6-16gb"), version("8.5-16gb"))
        assertEquals("8.7-16gb", StartNewVersion.newerInstalledThanActive(versions, active("8.5-16gb"), ayn)?.folder)
    }

    @Test
    fun `equal versions are not newer, whatever the package`() {
        val versions = listOf(version("8.6-16gb"), version("8.6-auto"))
        assertNull(StartNewVersion.newerInstalledThanActive(versions, active("8.6-auto"), ayn))
        assertNull(StartNewVersion.newerInstalledThanActive(listOf(version("v0.1.2", save)), active("v0.1.2"), save))
    }

    @Test
    fun `only older versions installed is no notice`() {
        val versions = listOf(version("8.6-16gb"), version("8.5-16gb"))
        assertNull(StartNewVersion.newerInstalledThanActive(versions, active("8.6-16gb"), ayn))
    }

    @Test
    fun `no active version is no notice`() {
        val versions = listOf(version("8.6-16gb"), version("8.5-16gb"))
        assertNull(StartNewVersion.newerInstalledThanActive(versions, active(null), ayn))
        // An active folder that is no longer installed has no tag to compare with.
        assertNull(StartNewVersion.newerInstalledThanActive(versions, active("8.4-16gb"), ayn))
    }

    @Test
    fun `of the newest tag, the active version's package wins, then the one installed last`() {
        val versions = listOf(version("8.6-auto", installedAt = 2), version("8.6-16gb", installedAt = 1), version("8.5-16gb"))
        assertEquals("8.6-16gb", StartNewVersion.newerInstalledThanActive(versions, active("8.5-16gb"), ayn)?.folder)
        val otherPackages = listOf(version("8.6-auto", installedAt = 1), version("8.6-12gb", installedAt = 2), version("8.5-16gb"))
        assertEquals("8.6-12gb", StartNewVersion.newerInstalledThanActive(otherPackages, active("8.5-16gb"), ayn)?.folder)
    }

    @Test
    fun `a pre-release never counts, like Browse's update badge`() {
        val versions = listOf(version("v0.3.0", save), version("v0.2.0", save), version("v0.1.0", save))
        val prereleases = StartNewVersion.prereleaseTags(listOf(release("v0.3.0", prerelease = true), release("v0.2.0", prerelease = false)))
        assertEquals(setOf("v0.3.0"), prereleases)
        assertEquals("v0.2.0", StartNewVersion.newerInstalledThanActive(versions, active("v0.1.0"), save, prereleases)?.folder)
        assertNull(StartNewVersion.newerInstalledThanActive(versions.take(1) + versions.last(), active("v0.1.0"), save, prereleases))
    }

    @Test
    fun `a pre-release suffix compares like Browse, ignored`() {
        val beta = listOf(version("v0.2.0-beta", save), version("v0.2.0", save))
        assertNull(StartNewVersion.newerInstalledThanActive(beta, active("v0.2.0"), save))
        assertNull(StartNewVersion.newerInstalledThanActive(beta, active("v0.2.0-beta"), save))
        val rc = listOf(version("8.7-rc1-16gb"), version("8.6-16gb"))
        assertEquals("8.7-rc1-16gb", StartNewVersion.newerInstalledThanActive(rc, active("8.6-16gb"), ayn)?.folder)
    }

    @Test
    fun `the notice says whether the active version still runs`() {
        val versions = listOf(version("8.6-16gb"), version("8.5-16gb"))
        assertTrue(StartNewVersion.newerInstalledThanActive(versions, active("8.5-16gb"), ayn)!!.keepsOldRunning)
        assertFalse(StartNewVersion.newerInstalledThanActive(versions, active("8.5-16gb", running = false), ayn)!!.keepsOldRunning)
    }
}
