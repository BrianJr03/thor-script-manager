package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.data.games.GameKind
import jr.brian.thorsm.data.games.GameUnit
import jr.brian.thorsm.data.games.GamesList
import jr.brian.thorsm.data.games.GamesSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesStateTest {
    private val list = GamesList(
        time = 1_765_200_000,
        version = "0.2.0",
        units = listOf(
            unit("eden", "0100F2C0115B6000", GameKind.SAVE, bytes = 1000, mtime = 300, name = null),
            unit("eden", "_shared", GameKind.SHARED, bytes = 50, mtime = 100),
            unit("eden", "01006F8002326000", GameKind.SAVE, bytes = 2000, mtime = 500, name = null),
            unit("eden", "0100A3D008C5C000", GameKind.SAVE, bytes = 4000, mtime = 200, name = null),
            unit("ppsspp", "ULUS10041DATA00", GameKind.SAVE, bytes = 7, mtime = 1, name = "Daxter"),
        ),
    )

    @Test
    fun `no games line yet means nothing is backed up, and a picker starts with the shared data alone`() {
        val eden = snapshot(chosen = mapOf("eden" to null)).states().getValue("eden")
        assertTrue(eden.noChoiceYet)
        assertEquals(0, eden.tickedCount)
        assertEquals(0L, eden.tickedBytes)
        assertEquals(4, eden.total)
        assertEquals(setOf("_shared"), eden.startSelection)
    }

    @Test
    fun `with a games line, its keys are ticked and a picker starts with them`() {
        val eden = snapshot(chosen = mapOf("eden" to listOf("01006F8002326000", "_shared", "gone for now"))).states().getValue("eden")
        assertFalse(eden.noChoiceYet)
        assertEquals(2, eden.tickedCount)
        assertEquals(2050L, eden.tickedBytes)
        assertEquals(setOf("01006F8002326000", "_shared"), eden.startSelection)
        // Unticking the shared data is kept.
        val noShared = snapshot(chosen = mapOf("eden" to listOf("01006F8002326000"))).states().getValue("eden")
        assertEquals(setOf("01006F8002326000"), noShared.startSelection)
    }

    @Test
    fun `keys never shown are new, and new ones come first, then the most recently played`() {
        val seen = mapOf("eden" to setOf("_shared", "01006F8002326000"))
        val eden = snapshot(chosen = mapOf("eden" to listOf("0100A3D008C5C000")), seen = seen).states().getValue("eden")
        assertEquals(listOf("0100F2C0115B6000", "0100A3D008C5C000", "01006F8002326000", "_shared"), eden.rows.map { it.key })
        assertEquals(listOf(true, true, false, false), eden.rows.map { it.new })
        assertEquals(2, eden.newCount)
        // One of the new ones is ticked already, so only one isn't backed up.
        assertEquals(1, eden.newUntickedCount)
        assertEquals(300_000L, eden.rows.first().playedAtMillis)
    }

    @Test
    fun `before anything was shown every game is new`() {
        val eden = snapshot(chosen = mapOf("eden" to null)).states().getValue("eden")
        assertEquals(4, eden.newCount)
        assertEquals(setOf("0100F2C0115B6000", "_shared", "01006F8002326000", "0100A3D008C5C000"), eden.keys)
    }

    @Test
    fun `rows show the name, or the key when there is none`() {
        val states = snapshot(chosen = mapOf("ppsspp" to listOf("ULUS10041DATA00"), "eden" to null)).states()
        val psp = states.getValue("ppsspp").rows.single()
        assertEquals("Daxter", psp.label)
        assertFalse(psp.shared)
        val switch = states.getValue("eden").rows.first { it.key == "0100F2C0115B6000" }
        assertNull(switch.name)
        assertEquals("0100F2C0115B6000", switch.label)
        assertTrue(states.getValue("eden").rows.single { it.key == "_shared" }.shared)
    }

    @Test
    fun `an emulator with no units, and a folder with no list, have no rows`() {
        val states = snapshot(chosen = mapOf("dolphin" to null)).states()
        val dolphin = states.getValue("dolphin")
        assertTrue(dolphin.listed)
        assertEquals(1_765_200_000_000L, dolphin.listedAtMillis)
        assertTrue(dolphin.rows.isEmpty())
        val unlisted = GamesSnapshot(list = null, chosen = mapOf("dolphin" to listOf("GALE01")), seen = emptyMap()).states()
        assertFalse(unlisted.getValue("dolphin").listed)
        assertNull(unlisted.getValue("dolphin").listedAtMillis)
        assertFalse(unlisted.getValue("dolphin").noChoiceYet)
        assertEquals(emptySet<String>(), unlisted.getValue("dolphin").startSelection)
    }

    @Test
    fun `what SaveScript found comes along, and rows keep their paths`() {
        val scanned = list.copy(scans = mapOf("eden" to EmulatorScan.SCANNED, "melonds" to EmulatorScan.NO_FOLDER))
        val states = GamesSnapshot(scanned, mapOf("eden" to null, "melonds" to null, "ppsspp" to null), emptyMap()).states()
        assertEquals(EmulatorScan.SCANNED, states.getValue("eden").scan)
        assertEquals(EmulatorScan.NO_FOLDER, states.getValue("melonds").scan)
        assertNull(states.getValue("ppsspp").scan)
        assertEquals("/p/ULUS10041DATA00", states.getValue("ppsspp").rows.single().path)
    }

    @Test
    fun `states keep the snapshot's emulator order`() {
        val chosen = linkedMapOf("ppsspp" to null, "dolphin" to null, "eden" to null)
        assertEquals(listOf("ppsspp", "dolphin", "eden"), snapshot(chosen = chosen).states().keys.toList())
    }

    @Test
    fun `an emulator a per-emulator list doesn't cover has no list yet, and each one's time is its own scan`() {
        val merged = list.copy(
            scans = mapOf("eden" to EmulatorScan.SCANNED, "ppsspp" to EmulatorScan.SCANNED),
            scanTimes = mapOf("eden" to 1_765_100_000L),
        )
        val states = GamesSnapshot(merged, mapOf("eden" to null, "ppsspp" to null, "dolphin" to null), emptyMap()).states()
        assertEquals(1_765_100_000_000L, states.getValue("eden").listedAtMillis)
        assertEquals(1_765_200_000_000L, states.getValue("ppsspp").listedAtMillis)
        assertTrue(states.getValue("eden").listed)
        assertFalse(states.getValue("dolphin").listed)
        assertNull(states.getValue("dolphin").listedAtMillis)
    }

    private fun snapshot(chosen: Map<String, List<String>?>, seen: Map<String, Set<String>> = emptyMap()) =
        GamesSnapshot(list, chosen, seen)

    private fun unit(emu: String, key: String, kind: GameKind, bytes: Long, mtime: Long, name: String? = null) =
        GameUnit(emu, key, kind, bytes, mtime, "/p/$key", name)
}
