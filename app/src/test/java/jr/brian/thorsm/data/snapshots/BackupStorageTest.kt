package jr.brian.thorsm.data.snapshots

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Backup storage summed per emulator from a parsed snapshot list. */
class BackupStorageTest {
    @Test
    fun `an empty list takes no space`() {
        val storage = BackupStorage.of(SnapshotListParser.parse("").snapshots)
        assertTrue(storage.emulators.isEmpty())
        assertEquals(0L, storage.bytes)
        assertEquals(0, storage.snapshots)
        // A bar's full length is never 0.
        assertEquals(1L, storage.largestBytes)
    }

    @Test
    fun `one emulator sums its snapshots`() {
        val list = SnapshotListParser.parse(
            """
            SNAP dolphin 20261201-100000 1764583200 1000 3 2509 1
            SNAP dolphin 20261202-100000 1764669600 2500 3 2509 0
            """.trimIndent(),
        )
        val storage = BackupStorage.of(list.snapshots)
        assertEquals(listOf(EmulatorStorage("dolphin", 3_500, 2)), storage.emulators)
        assertEquals(3_500L, storage.bytes)
        assertEquals(2, storage.snapshots)
        assertEquals(3_500L, storage.largestBytes)
    }

    @Test
    fun `every kind of snapshot counts under its emulator, largest emulator first`() {
        val list = SnapshotListParser.parse(
            """
            SNAP retroarch 20261201-100000 1764583200 100 1 - 0
            SNAP dolphin 20261201-100000 1764583200 5000 3 2509 1
            SNAP aethersx2 20261201-100000 1764583200 800 2 - 0
            SNAP aethersx2 20261202-100000-imported 1764669600 900 2 - 0
            SNAP aethersx2 20261203-100000-prerestore 1764756000 700 2 - 0
            SNAP retroarch 20261202-100000-premove 1764669600 50 1 - 0
            """.trimIndent(),
        )
        assertEquals(6, list.snapshots.size)
        val storage = BackupStorage.of(list.snapshots)
        assertEquals(
            listOf(
                EmulatorStorage("dolphin", 5_000, 1),
                EmulatorStorage("aethersx2", 2_400, 3),
                EmulatorStorage("retroarch", 150, 2),
            ),
            storage.emulators,
        )
        assertEquals(7_550L, storage.bytes)
        assertEquals(6, storage.snapshots)
        assertEquals(5_000L, storage.largestBytes)
    }

    @Test
    fun `emulators the same size stay in id order`() {
        val list = SnapshotListParser.parse(
            """
            SNAP ppsspp 20261201-100000 1764583200 10 1 - 0
            SNAP citra 20261201-100000 1764583200 10 1 - 0
            """.trimIndent(),
        )
        assertEquals(listOf("citra", "ppsspp"), BackupStorage.of(list.snapshots).emulators.map { it.emulator })
    }
}
