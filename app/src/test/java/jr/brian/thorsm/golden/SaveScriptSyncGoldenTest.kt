package jr.brian.thorsm.golden

import jr.brian.thorsm.data.sync.SyncRequest
import jr.brian.thorsm.data.sync.SyncResult
import jr.brian.thorsm.data.sync.SyncResultParser
import jr.brian.thorsm.data.sync.SyncRun
import jr.brian.thorsm.data.sync.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * savescript_sync.txt as the save sync v1 contract (save-script #112) has SaveScript 0.1.11 write it, hand-written to
 * the contract until a real one is captured, parsed and pinned to checked-in snapshots.
 */
class SaveScriptSyncGoldenTest {

    @Test
    fun `every sync file reads the same as last time`() {
        listOf("status", "conflict", "done", "invalid").forEach { name ->
            Golden.check("$DIR/$name.golden", describe(parse(name)))
        }
    }

    @Test
    fun `a status run lists each group with its members, a never synced group has no last sync`() {
        val result = parse("status")
        assertEquals(SyncRun.STATUS, result.run)
        assertEquals("0.1.11", result.version)
        assertEquals(listOf("g1", "g2"), result.groups.map { it.id })
        val pending = result.groups[1]
        assertEquals(SyncState.PENDING, pending.state)
        assertEquals("open", pending.reason)
        assertNull(pending.last)
        assertTrue(pending.members.first { it.emulator == "bananative" }.changedSinceSync)
    }

    @Test
    fun `a conflict shows both saves, and undo is the target's pre-sync snapshot`() {
        val group = parse("conflict").groups.single()
        assertEquals(SyncState.CONFLICT, group.state)
        assertNull(group.reason)
        assertEquals(listOf(2_097_152L, 2_359_296L), group.members.map { it.liveBytes })
        assertTrue(group.members.all { it.changedSinceSync })
        assertEquals("bananative" to "2026-12-16_070000-presync", group.last?.undo)
    }

    @Test
    fun `an invalid group and a member with no save keep their dashes as nulls`() {
        val groups = parse("invalid").groups
        assertEquals(listOf(SyncState.INVALID, SyncState.ERROR), groups.map { it.state })
        val missing = groups[0].members.first { it.emulator == "asterwake" }
        assertFalse(missing.installed)
        assertNull(missing.liveMtime)
        assertNull(missing.liveBytes)
    }

    @Test
    fun `not a sync file, and a state it doesn't know still shows`() {
        assertNull(SyncResultParser.parse(""))
        assertNull(SyncResultParser.parse("MOVE\t1\t0.1.6\tdone\n"))
        assertNull(SyncResultParser.parse("SYNC\t1\t0.1.11\tmaybe\n"))
        val odd = SyncResultParser.parse("SYNC\t1\t0.1.11\tstatus\r\nGROUP\tg1\tlater\t-\r\nNOTE\tx\r\n")
        assertEquals(SyncState.ERROR, odd?.groups?.single()?.state)
    }

    @Test
    fun `the request file is tab separated, and refuses ids SaveScript won't take`() {
        assertEquals("GROUP\tg1\nSRC\tasterwake\n", SyncRequest("g1", "asterwake").requestText())
        assertNull(SyncRequest("G1", "asterwake").requestText())
        assertNull(SyncRequest("g1\tx", "asterwake").requestText())
        assertNull(SyncRequest("a2345678901234567", "asterwake").requestText())
        assertNull(SyncRequest("g1", "-x").requestText())
        assertNull(SyncRequest("g1", null).requestText())
        // Undo (A7): no SRC; SaveScript puts back only this game from LAST's -presync snapshot.
        assertEquals("GROUP\tg1\nUNDO\t1\n", SyncRequest.undo("g1").requestText())
        assertNull(SyncRequest.undo("G1").requestText())
    }

    @Test
    fun `FORCE 1 follows SRC only when the user confirmed a smaller save (A17, A18)`() {
        assertEquals("GROUP\tg1\nSRC\tasterwake\nFORCE\t1\n", SyncRequest("g1", "asterwake", force = true).requestText())
        assertEquals("GROUP\tg1\nSRC\tasterwake\n", SyncRequest("g1", "asterwake", force = false).requestText())
        assertNull(SyncRequest("G1", "asterwake", force = true).requestText())
        // Undo never checks the shrink hold, so it never sends FORCE.
        assertEquals("GROUP\tg1\nUNDO\t1\n", SyncRequest("g1", null, undo = true, force = true).requestText())
    }

    private fun parse(name: String): SyncResult = requireNotNull(SyncResultParser.parse(File("$INPUT/$name.txt").readText())) { name }

    private fun describe(result: SyncResult): String = buildString {
        appendLine("time=${result.time} version=${result.version} run=${result.run.word}")
        result.groups.forEach { group ->
            appendLine("group ${group.id} state=${group.state.word} reason=${group.reason}")
            group.members.forEach {
                appendLine("  member ${it.emulator} ${it.key} installed=${it.installed} mtime=${it.liveMtime} bytes=${it.liveBytes} changed=${it.changedSinceSync}")
            }
            group.last?.let { appendLine("  last time=${it.time} ${it.source} -> ${it.target} pre=${it.preSnapshot} undo=${it.undo}") }
        }
    }

    private companion object {
        const val DIR = "savescript/sync"
        const val INPUT = "src/test/resources/golden/$DIR"
    }
}
