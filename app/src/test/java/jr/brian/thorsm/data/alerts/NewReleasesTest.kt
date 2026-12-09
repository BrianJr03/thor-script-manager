package jr.brian.thorsm.data.alerts

import jr.brian.thorsm.data.github.Release
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class NewReleasesTest {

    private fun release(tag: String, published: String?) =
        Release(tag, tag, published?.let(Instant::parse), notes = "", prerelease = false, assets = emptyMap())

    private val list = listOf(
        release("8.3", "2026-10-01T00:00:00Z"),
        release("8.5", "2026-12-01T00:00:00Z"),
        release("8.4", "2026-11-01T00:00:00Z"),
        release("undated", null),
    )

    @Test
    fun nothingIsNewBeforeAFirstListWasSeen() {
        assertEquals(emptyList<Release>(), newReleases(list, seenUpTo = null))
    }

    @Test
    fun releasesAfterTheSeenOneAreNewestFirst() {
        val fresh = newReleases(list, Instant.parse("2026-10-01T00:00:00Z"))
        assertEquals(listOf("8.5", "8.4"), fresh.map { it.tag })
    }

    @Test
    fun theSeenReleaseItselfIsNotNew() {
        assertEquals(emptyList<Release>(), newReleases(list, Instant.parse("2026-12-01T00:00:00Z")))
    }
}
