package jr.brian.thorsm.data.games

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The games list is made once per version folder per app run, and the starter follows the target folder. */
class GamesListOnceTest {
    @Test
    fun `the list is made once per folder, and again for another folder`() = runTest {
        val made = mutableListOf<String>()
        val once = OncePerFolder(ready = { true })
        assertEquals("v0.1.3", once.run("v0.1.3") { made += "v0.1.3"; "v0.1.3" })
        assertNull(once.run("v0.1.3") { made += "again"; "again" })
        assertEquals("v0.1.4", once.run("v0.1.4") { made += "v0.1.4"; "v0.1.4" })
        assertEquals(listOf("v0.1.3", "v0.1.4"), made)
    }

    @Test
    fun `without root nothing runs, and the folder is tried again once root is there`() = runTest {
        var root = false
        var runs = 0
        val once = OncePerFolder(ready = { root })
        assertNull(once.run("v0.1.3") { runs++ })
        assertEquals(0, runs)
        root = true
        once.run("v0.1.3") { runs++ }
        once.run("v0.1.3") { runs++ }
        assertEquals(1, runs)
    }

    @Test
    fun `callers asking at once share one run`() = runTest {
        var runs = 0
        val once = OncePerFolder(ready = { true })
        // The app start, the bottom screen's note and the top screen, all at launch.
        val results = List(3) {
            async {
                once.run("v0.1.3") {
                    delay(1_000)
                    ++runs
                }
            }
        }.awaitAll()
        assertEquals(1, runs)
        assertEquals(1, results.count { it != null })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `a run that is cancelled or fails leaves the folder to the next caller`() = runTest {
        val once = OncePerFolder(ready = { true })
        val cancelled = launch { once.run("v0.1.3") { delay(10_000) } }
        // Started, not finished: the screen that asked went away mid-run.
        runCurrent()
        cancelled.cancel()
        runCatching { once.run("v0.1.3") { throw IllegalStateException("root shell went away") } }
        var runs = 0
        once.run("v0.1.3") { runs++ }
        assertEquals(1, runs)
    }

    @Test
    fun `the followed folder is each new target folder, with the state read once it's missing`() = runTest {
        val folders = ArrayDeque(listOf(null, "v0.1.2", "v0.1.2", "v0.1.3", "v0.1.3"))
        var current: String? = null
        var loaded = false
        var refreshes = 0
        val seen = followedFolder(
            current = { current },
            needsRefresh = { !loaded },
            refresh = {
                refreshes++
                loaded = true
            },
            periodMs = 1_000,
        ).let { flow ->
            launch {
                // Each look at the state moves on to the next folder in the list.
                while (folders.isNotEmpty()) {
                    current = folders.removeFirst()
                    delay(1_000)
                }
            }
            flow.take(2).toList()
        }
        assertEquals(listOf("v0.1.2", "v0.1.3"), seen)
        assertEquals(1, refreshes)
    }
}
