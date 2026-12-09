package jr.brian.thorsm.data.status

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The light running checks for the scripts not shown: every 45 s, sooner when nudged, unknown after 90 s of no answer. */
@OptIn(ExperimentalCoroutinesApi::class)
class StatusCadenceTest {
    private val save = "savescript"
    private val other = "otherscript"

    /** A script's answers in order; the last one repeats. Records the virtual time of every check. */
    private class FakeChecks(private val scope: TestScope, vararg answers: Pair<String, List<Boolean?>>) {
        private val left = answers.associate { (id, list) -> id to list.toMutableList() }
        val times = mutableListOf<Long>()

        fun answer(id: String): Boolean? {
            times += scope.testScheduler.currentTime
            val list = left.getValue(id)
            return if (list.size > 1) list.removeAt(0) else list.first()
        }
    }

    private fun TestScope.cadence(checks: FakeChecks) = StatusCadence(check = { checks.answer(it) }, now = { testScheduler.currentTime })

    @Test
    fun `checks right away, then every 45 seconds`() = runTest {
        val checks = FakeChecks(this, save to listOf(true, false))
        val seen = mutableListOf<Map<String, Boolean?>>()
        backgroundScope.launch { cadence(checks).watch(listOf(save), emptyFlow()).collect { seen += it } }
        runCurrent()
        assertEquals(listOf(mapOf(save to true)), seen)

        advanceTimeBy(StatusCadence.INTERVAL_MS - 1)
        runCurrent()
        assertEquals(1, seen.size)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(mapOf(save to false), seen.last())
        assertEquals(listOf(0L, StatusCadence.INTERVAL_MS), checks.times)
    }

    @Test
    fun `every script not shown is checked each round`() = runTest {
        val checks = FakeChecks(this, save to listOf(true), other to listOf(false))
        val seen = mutableListOf<Map<String, Boolean?>>()
        backgroundScope.launch { cadence(checks).watch(listOf(save, other), emptyFlow()).collect { seen += it } }
        runCurrent()
        assertEquals(mapOf(save to true, other to false), seen.single())
    }

    @Test
    fun `a failed check keeps the last answer until 90 seconds have passed, then it's unknown`() = runTest {
        val checks = FakeChecks(this, save to listOf(true, null))
        val seen = mutableListOf<Map<String, Boolean?>>()
        backgroundScope.launch { cadence(checks).watch(listOf(save), emptyFlow()).collect { seen += it } }
        runCurrent()
        assertEquals(true, seen.last()[save])

        // 45 s: the check fails, the answer from 0 s still stands.
        advanceTimeBy(StatusCadence.INTERVAL_MS)
        runCurrent()
        assertEquals(2, seen.size)
        assertEquals(true, seen.last()[save])

        // 90 s: no good check in 90 s, so the state is unknown.
        advanceTimeBy(StatusCadence.INTERVAL_MS)
        runCurrent()
        assertEquals(3, seen.size)
        assertNull(seen.last()[save])
    }

    @Test
    fun `never answered is unknown`() = runTest {
        val checks = FakeChecks(this, save to listOf(null))
        val seen = mutableListOf<Map<String, Boolean?>>()
        backgroundScope.launch { cadence(checks).watch(listOf(save), emptyFlow()).collect { seen += it } }
        runCurrent()
        assertEquals(mapOf(save to null), seen.single())
    }

    @Test
    fun `a nudge checks again now, and the 45 seconds count from there`() = runTest {
        val checks = FakeChecks(this, save to listOf(false, true))
        val nudges = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        val seen = mutableListOf<Map<String, Boolean?>>()
        backgroundScope.launch { cadence(checks).watch(listOf(save), nudges).collect { seen += it } }
        runCurrent()

        advanceTimeBy(10_000)
        nudges.tryEmit(Unit)
        runCurrent()
        assertEquals(listOf(0L, 10_000L), checks.times)
        assertEquals(true, seen.last()[save])

        advanceTimeBy(StatusCadence.INTERVAL_MS)
        runCurrent()
        assertEquals(listOf(0L, 10_000L, 10_000L + StatusCadence.INTERVAL_MS), checks.times)
    }

    @Test
    fun `a nudge right after a round started is answered by that round`() = runTest {
        val checks = FakeChecks(this, save to listOf(true))
        val nudges = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        backgroundScope.launch { cadence(checks).watch(listOf(save), nudges).collect { } }
        runCurrent()

        // The panel coming back both restarts the watch and nudges: one check, not two.
        advanceTimeBy(500)
        nudges.tryEmit(Unit)
        runCurrent()
        assertEquals(listOf(0L), checks.times)

        advanceTimeBy(StatusCadence.INTERVAL_MS)
        runCurrent()
        assertEquals(listOf(0L, StatusCadence.INTERVAL_MS), checks.times)
    }

    @Test
    fun `answers outlive a watch, so a restarted watch still knows them until they're stale`() = runTest {
        val checks = FakeChecks(this, save to listOf(true, null))
        val cadence = cadence(checks)
        val first = backgroundScope.launch { cadence.watch(listOf(save), emptyFlow()).collect { } }
        runCurrent()
        first.cancel()

        advanceTimeBy(StatusCadence.STALE_MS - 1)
        assertEquals(true, cadence.known(listOf(save))[save])
        advanceTimeBy(1)
        assertNull(cadence.known(listOf(save))[save])
    }
}
