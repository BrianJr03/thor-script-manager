package jr.brian.thorsm.data.alerts

import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.time.Instant

class ReleaseCheckTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val ayn = AynRamScriptProfile
    private val other = TestProfiles.OTHER
    private val profiles = listOf(ayn, other)

    private fun release(tag: String, published: String) =
        Release(tag, tag, Instant.parse(published), notes = "", prerelease = false, assets = emptyMap())

    private data class Alert(val profileId: String, val tags: List<String>, val notificationId: Int)

    /** Fake steps: per-profile releases, seen times and alerts settings; records what was notified and offered. */
    private class FakeSteps(
        val releases: Map<String, Result<List<Release>>>,
        val seen: MutableMap<String, Instant?>,
        val alertsOn: Set<String>,
    ) : ReleaseCheckSteps {
        val alerts = mutableListOf<Alert>()
        val fetched = mutableListOf<String>()

        override suspend fun alertsOn(profile: ScriptProfile) = profile.id in alertsOn
        override suspend fun fetch(profile: ScriptProfile): Result<List<Release>> {
            fetched += profile.id
            return releases.getValue(profile.id)
        }

        override suspend fun seenUpTo(profile: ScriptProfile) = seen[profile.id]
        override suspend fun offer(profile: ScriptProfile, releases: List<Release>) {
            seen[profile.id] = releases.maxOf { requireNotNull(it.publishedAt) }
        }

        override fun notify(profile: ScriptProfile, fresh: List<Release>, notificationId: Int) {
            alerts += Alert(profile.id, fresh.map { it.tag }, notificationId)
        }
    }

    @Test
    fun `each script is checked against its own seen release and alerts under its own id`() = runBlocking {
        val steps = FakeSteps(
            releases = mapOf(
                ayn.id to Result.success(listOf(release("8.6", "2026-12-01T00:00:00Z"), release("8.5", "2026-11-01T00:00:00Z"))),
                other.id to Result.success(listOf(release("2.0", "2026-12-05T00:00:00Z"), release("1.0", "2026-10-01T00:00:00Z"))),
            ),
            seen = mutableMapOf(ayn.id to Instant.parse("2026-11-01T00:00:00Z"), other.id to Instant.parse("2026-12-05T00:00:00Z")),
            alertsOn = setOf(ayn.id, other.id),
        )
        assertTrue(checkReleases(profiles, steps).isSuccess)
        // OtherScript's newest was already seen, so only AynRamScript alerts.
        assertEquals(listOf(Alert(ayn.id, listOf("8.6"), releaseNotificationId(ayn.id))), steps.alerts)
        assertEquals(Instant.parse("2026-12-01T00:00:00Z"), steps.seen[ayn.id])

        steps.seen[other.id] = Instant.parse("2026-10-01T00:00:00Z")
        steps.alerts.clear()
        checkReleases(profiles, steps)
        assertEquals(listOf(Alert(other.id, listOf("2.0"), releaseNotificationId(other.id))), steps.alerts)
    }

    @Test
    fun `AynRamScript keeps its old notification id and other scripts get their own`() {
        assertEquals(1, releaseNotificationId(ayn.id))
        assertNotEquals(releaseNotificationId(ayn.id), releaseNotificationId(other.id))
        assertEquals(releaseNotificationId(other.id), releaseNotificationId("otherscript"))
    }

    @Test
    fun `notification ids don't depend on the registry's order`() = runBlocking {
        fun steps() = FakeSteps(
            releases = mapOf(
                ayn.id to Result.success(listOf(release("8.6", "2026-12-01T00:00:00Z"))),
                other.id to Result.success(listOf(release("2.0", "2026-12-05T00:00:00Z"))),
            ),
            seen = mutableMapOf(ayn.id to Instant.parse("2026-11-01T00:00:00Z"), other.id to Instant.parse("2026-10-01T00:00:00Z")),
            alertsOn = setOf(ayn.id, other.id),
        )
        val inOrder = steps().also { checkReleases(listOf(ayn, other), it) }
        val reversed = steps().also { checkReleases(listOf(other, ayn), it) }
        assertEquals(inOrder.alerts.toSet(), reversed.alerts.toSet())
        assertEquals(setOf(ayn.id to 1, other.id to releaseNotificationId(other.id)), inOrder.alerts.map { it.profileId to it.notificationId }.toSet())
    }

    @Test
    fun `a script with alerts off isn't fetched`() = runBlocking {
        val steps = FakeSteps(
            releases = mapOf(other.id to Result.success(listOf(release("2.0", "2026-12-05T00:00:00Z")))),
            seen = mutableMapOf(other.id to Instant.parse("2026-10-01T00:00:00Z")),
            alertsOn = setOf(other.id),
        )
        assertTrue(checkReleases(profiles, steps).isSuccess)
        assertEquals(listOf(other.id), steps.fetched)
        assertEquals(listOf(Alert(other.id, listOf("2.0"), releaseNotificationId(other.id))), steps.alerts)
    }

    @Test
    fun `one script failing still checks the others and fails the run`() = runBlocking {
        val steps = FakeSteps(
            releases = mapOf(
                ayn.id to Result.failure(IOException("offline")),
                other.id to Result.success(listOf(release("2.0", "2026-12-05T00:00:00Z"))),
            ),
            seen = mutableMapOf(other.id to Instant.parse("2026-10-01T00:00:00Z")),
            alertsOn = setOf(ayn.id, other.id),
        )
        assertTrue(checkReleases(profiles, steps).isFailure)
        assertEquals(listOf(Alert(other.id, listOf("2.0"), releaseNotificationId(other.id))), steps.alerts)
    }

    @Test
    fun `seen releases are kept per script`() {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, _ ->
            val aynSeen = SeenReleases(store, ayn.id)
            val otherSeen = SeenReleases(store, other.id)
            aynSeen.markSeen(listOf(release("8.6", "2026-12-01T00:00:00Z")))
            assertEquals(Instant.parse("2026-12-01T00:00:00Z"), aynSeen.seenUpTo())
            assertNull(otherSeen.seenUpTo())
            otherSeen.markSeen(listOf(release("2.0", "2026-10-01T00:00:00Z")))
            assertEquals(Instant.parse("2026-10-01T00:00:00Z"), otherSeen.seenUpTo())
            assertEquals(Instant.parse("2026-12-01T00:00:00Z"), aynSeen.seenUpTo())
        }
    }
}
