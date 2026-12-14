package jr.brian.thorsm.ui.browse

import jr.brian.thorsm.data.ReleasesState
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.domain.InstalledVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Browse's cards: their order, the installed / update / active badges for both tag styles, and the latest release. */
class BrowseCardsTest {
    private val ayn = AynRamScriptProfile
    private val save = SaveScriptProfile
    private val profiles = ProfileRegistry.BUILT_IN

    private fun release(tag: String, prerelease: Boolean = false) =
        Release(tag, tag, Instant.parse("2026-12-01T10:00:00Z"), "", prerelease, emptyMap())

    private fun snapshot(profile: ScriptProfile, vararg tags: String, running: Boolean? = false) = ScriptSnapshot(
        loaded = true,
        storageGranted = true,
        versions = tags.map { InstalledVersion(it, it, null, "/sdcard/Download/${profile.installDir}/$it", null, emptyList(), false, 0) },
        active = ScriptSnapshot.EMPTY_ACTIVE.copy(running = running),
        profile = profile,
    )

    private fun loaded(vararg releases: Release) = ReleasesState(releases = releases.toList(), loaded = true)

    @Test
    fun `Browse lists SaveScript first, then the others in registry order`() {
        assertEquals(listOf(save, ayn), BrowseCards.order(ProfileRegistry(profiles)))
        val other = TestProfiles.OTHER
        assertEquals(listOf(save, ayn, other), BrowseCards.order(ProfileRegistry(listOf(ayn, other, save))))
        assertEquals(listOf(ayn, other), BrowseCards.order(ProfileRegistry(listOf(ayn, other))))
    }

    @Test
    fun `one card per script in registry order, whichever is active`() {
        val cards = BrowseCards.of(profiles, save.id, emptyMap(), emptyMap())
        assertEquals(listOf(ayn.id, save.id), cards.map { it.profileId })
        assertEquals(listOf("AynRamScript", "SaveScript"), cards.map { it.name })
        assertEquals(listOf(ayn.repo, save.repo), cards.map { it.repo })
    }

    @Test
    fun `only the active script is marked active`() {
        val cards = BrowseCards.of(profiles, save.id, emptyMap(), emptyMap())
        assertEquals(listOf(false, true), cards.map { it.active })
    }

    @Test
    fun `before the first read nothing is claimed about installs or running`() {
        val card = BrowseCards.card(ayn, active = true, snapshot = ScriptSnapshot(profile = ayn), releases = ReleasesState())
        assertFalse(card.loaded)
        assertNull(card.installedTag)
        assertNull(card.running)
        assertFalse(card.updateAvailable)
        assertEquals(LatestRelease.Checking, card.latest)
    }

    @Test
    fun `nothing installed is not installed, with no update`() {
        val card = BrowseCards.card(save, active = false, snapshot = snapshot(save), releases = loaded(release("v0.1.0")))
        assertTrue(card.loaded)
        assertNull(card.installedTag)
        assertFalse(card.updateAvailable)
        assertEquals(false, card.running)
    }

    @Test
    fun `the newest installed tag shows, with numeric order for both tag styles`() {
        assertEquals("8.10", BrowseCards.card(ayn, true, snapshot(ayn, "8.9", "8.10", "8.3"), loaded()).installedTag)
        assertEquals("v0.10.0", BrowseCards.card(save, true, snapshot(save, "v0.9.0", "v0.10.0"), loaded()).installedTag)
    }

    @Test
    fun `an update is available when the latest release is newer than everything installed`() {
        assertTrue(BrowseCards.card(ayn, true, snapshot(ayn, "8.5"), loaded(release("8.6"), release("8.5"))).updateAvailable)
        assertTrue(BrowseCards.card(save, true, snapshot(save, "v0.1.0"), loaded(release("v0.2.0"), release("v0.1.0"))).updateAvailable)
        assertTrue(BrowseCards.card(ayn, true, snapshot(ayn, "8.9"), loaded(release("8.10"))).updateAvailable)
    }

    @Test
    fun `no update once the latest is installed, or something newer is`() {
        assertFalse(BrowseCards.card(ayn, true, snapshot(ayn, "8.5", "8.6"), loaded(release("8.6"), release("8.5"))).updateAvailable)
        assertFalse(BrowseCards.card(save, true, snapshot(save, "v0.1.0"), loaded(release("v0.1.0"))).updateAvailable)
        assertFalse(BrowseCards.card(ayn, true, snapshot(ayn, "8.7"), loaded(release("8.6"))).updateAvailable)
    }

    @Test
    fun `a pre-release is never an update and isn't shown as latest while a release exists`() {
        val card = BrowseCards.card(save, true, snapshot(save, "v0.1.0"), loaded(release("v0.2.0-beta", prerelease = true), release("v0.1.0")))
        assertFalse(card.updateAvailable)
        assertEquals(LatestRelease.Found(release("v0.1.0")), card.latest)
        // With nothing but pre-releases, the newest one shows (marked as such on screen), still not as an update.
        val only = BrowseCards.card(save, true, snapshot(save, "v0.1.0"), loaded(release("v0.3.0", prerelease = true)))
        assertEquals(LatestRelease.Found(release("v0.3.0", prerelease = true)), only.latest)
        assertFalse(only.updateAvailable)
    }

    @Test
    fun `the latest release line follows the fetch`() {
        assertEquals(LatestRelease.Checking, BrowseCards.card(ayn, true, null, ReleasesState(loading = true)).latest)
        assertEquals(LatestRelease.Unreachable, BrowseCards.card(ayn, true, null, ReleasesState(error = "HTTP 403")).latest)
        assertEquals(LatestRelease.None, BrowseCards.card(ayn, true, null, loaded()).latest)
        // A list already in keeps showing while it's fetched again.
        val refetching = ReleasesState(releases = listOf(release("8.6")), loaded = true, loading = true)
        assertEquals(LatestRelease.Found(release("8.6")), BrowseCards.card(ayn, true, null, refetching).latest)
    }

    @Test
    fun `the card says when a newer installed version isn't running yet, pre-releases aside`() {
        val installed = snapshot(save, "v0.1.2", "v0.1.1", running = true)
        val onOld = installed.copy(active = installed.active.copy(activeFolder = "v0.1.1"))
        assertEquals("v0.1.2", BrowseCards.card(save, true, onOld, loaded(release("v0.1.2"))).notRunningYet?.folder)
        assertNull(BrowseCards.card(save, true, onOld, loaded(release("v0.1.2", prerelease = true))).notRunningYet)
        val onNew = installed.copy(active = installed.active.copy(activeFolder = "v0.1.2"))
        assertNull(BrowseCards.card(save, true, onNew, loaded()).notRunningYet)
        // Nothing active, or nothing read yet: no notice.
        assertNull(BrowseCards.card(save, true, installed, loaded()).notRunningYet)
        assertNull(BrowseCards.card(save, true, null, loaded()).notRunningYet)
    }

    @Test
    fun `a hidden notice stays hidden per script until a newer version is installed`() {
        val installed = snapshot(save, "v0.1.2", "v0.1.1", running = true)
        val onOld = installed.copy(active = installed.active.copy(activeFolder = "v0.1.1"))
        assertNull(BrowseCards.card(save, true, onOld, loaded(), hiddenTag = "v0.1.2").notRunningYet)
        val newer = snapshot(save, "v0.1.3", "v0.1.2", "v0.1.1", running = true).let { it.copy(active = it.active.copy(activeFolder = "v0.1.1")) }
        assertEquals("v0.1.3", BrowseCards.card(save, true, newer, loaded(), hiddenTag = "v0.1.2").notRunningYet?.folder)
        // Each script's own hidden tag: hiding AynRamScript's doesn't touch SaveScript's card.
        val cards = BrowseCards.of(profiles, save.id, mapOf(save.id to onOld), emptyMap(), hiddenTags = mapOf(ayn.id to "v0.1.2"))
        assertEquals("v0.1.2", cards.first { it.profileId == save.id }.notRunningYet?.folder)
        val hidden = BrowseCards.of(profiles, save.id, mapOf(save.id to onOld), emptyMap(), hiddenTags = mapOf(save.id to "v0.1.2"))
        assertNull(hidden.first { it.profileId == save.id }.notRunningYet)
    }

    @Test
    fun `running state comes from the script's own read`() {
        assertEquals(true, BrowseCards.card(ayn, true, snapshot(ayn, "8.6", running = true), loaded()).running)
        assertNull(BrowseCards.card(ayn, true, snapshot(ayn, "8.6", running = null), loaded()).running)
    }

    @Test
    fun `each built-in script has its own description, and others share one`() {
        val built = ProfileRegistry.BUILT_IN.map { scriptDescription(it.id) }
        assertEquals(built.size, built.toSet().size)
        assertNotEquals(scriptDescription(TestProfiles.OTHER.id), scriptDescription(ayn.id))
        assertEquals(scriptDescription(TestProfiles.OTHER.id), scriptDescription("anything else"))
    }
}
