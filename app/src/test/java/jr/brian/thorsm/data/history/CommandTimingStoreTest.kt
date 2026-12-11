package jr.brian.thorsm.data.history

import jr.brian.thorsm.data.settings.InMemoryPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandTimingStoreTest {
    private val store = InMemoryPreferences()

    @Test
    fun `nothing kept before the first run`() = runBlocking {
        assertNull(CommandTimingStore(store, PROFILE).estimateMs(BACKUP))
    }

    @Test
    fun `keeps the last five runs per command`() = runBlocking {
        val timings = CommandTimingStore(store, PROFILE)
        (1L..7L).forEach { timings.record(BACKUP, it * 10_000L) }
        timings.record(REPORT, 3_000L)
        assertEquals(listOf(30_000L, 40_000L, 50_000L, 60_000L, 70_000L), timings.durationsMs(BACKUP))
        assertEquals(50_000L, timings.estimateMs(BACKUP))
        assertEquals(listOf(3_000L), timings.durationsMs(REPORT))
    }

    @Test
    fun `short runs aren't kept`() = runBlocking {
        val timings = CommandTimingStore(store, PROFILE)
        timings.record(BACKUP, 1_000L)
        assertNull(timings.estimateMs(BACKUP))
    }

    @Test
    fun `each profile keeps its own times`() = runBlocking {
        CommandTimingStore(store, PROFILE).record(BACKUP, 60_000L)
        assertNull(CommandTimingStore(store, "other").estimateMs(BACKUP))
    }

    @Test
    fun `the codec skips broken lines and numbers`() {
        val decoded = CommandTimingCodec.decode("BACKUP_NOW\t1000,x,3000\nbroken\n\tbad\nREPORT\t")
        assertEquals(mapOf(BACKUP to listOf(1_000L, 3_000L)), decoded)
        assertEquals(decoded, CommandTimingCodec.decode(CommandTimingCodec.encode(decoded)))
    }

    private companion object {
        const val PROFILE = "savescript"
        const val BACKUP = "BACKUP_NOW"
        const val REPORT = "REPORT"
    }
}
