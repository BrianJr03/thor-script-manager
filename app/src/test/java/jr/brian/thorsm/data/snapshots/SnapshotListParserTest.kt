package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** savescript_list.txt: the lines SaveScript writes, and everything else a file on shared storage could hold. */
class SnapshotListParserTest {
    @Test
    fun `reads SaveScript's SNAP lines in their order`() {
        val list = SnapshotListParser.parse(
            """
            SNAP bananative 2026-12-09_222349 1796873029 10668 2 0.3.54 0
            SNAP dolphin 2026-12-09_222144 1796872904 28648292 186 2609b 0
            SNAP peanuts 2026-12-09_222152 1796872912 2306 2 0.1.11 0
            SNAP peanuts 2026-12-09_224045-prerestore 1796874045 2381950 36 0.1.11 1
            """.trimIndent() + "\n",
        )
        assertEquals(emptyList<Any>(), list.skipped)
        assertEquals(
            listOf("bananative", "dolphin", "peanuts", "peanuts"),
            list.snapshots.map { it.emulator },
        )
        val dolphin = list.snapshots[1]
        assertEquals(Snapshot("dolphin", "2026-12-09_222144", 1_796_872_904, 28_648_292, 186, "2609b", states = false), dolphin)
        val pre = list.snapshots[3]
        assertTrue(pre.states)
        // No header read yet: its id says it's a pre-restore snapshot.
        assertNull(pre.reason)
        assertTrue(pre.preRestore)
        assertFalse(dolphin.preRestore)
    }

    @Test
    fun `an empty file is an empty list`() {
        assertEquals(SnapshotList(emptyList()), SnapshotListParser.parse(""))
        assertEquals(SnapshotList(emptyList()), SnapshotListParser.parse("\n\n"))
    }

    @Test
    fun `no version is null, a version with spaces arrives with underscores`() {
        val list = SnapshotListParser.parse(
            "SNAP retroarch 2026-12-01_120000 1796000000 4096 3 - 0\nSNAP ppsspp 2026-12-01_120001 1796000001 1 1 1.19.3_(gold) 0\n",
        )
        assertNull(list.snapshots[0].emulatorVersion)
        assertEquals("1.19.3_(gold)", list.snapshots[1].emulatorVersion)
    }

    @Test
    fun `CRLF line ends, a byte order mark and extra blanks are fine`() {
        val list = SnapshotListParser.parse("\uFEFFSNAP dolphin 2026-12-09_222144  1796872904 1 1 2609b 0 \r\n")
        assertEquals(1, list.snapshots.size)
        assertEquals("dolphin", list.snapshots[0].emulator)
        assertEquals(emptyList<Any>(), list.skipped)
    }

    @Test
    fun `lines that don't fit are skipped with their number and why`() {
        val text = listOf(
            "SNAP dolphin 2026-12-09_222144 1796872904 1 1 2609b 0",
            "SNAP ../etc 2026-12-09_222144 1 1 1 - 0",
            "SNAP dolphin ../../data 1 1 1 - 0",
            "SNAP -rf 2026-12-09_222144 1 1 1 - 0",
            "SNAP dolphin -x 1 1 1 - 0",
            "SNAP dolphin 2026-12-09_000000 soon 1 1 - 0",
            "SNAP dolphin 2026-12-09_000001 1 -5 1 - 0",
            "SNAP dolphin 2026-12-09_000002 1 1 1.5 - 0",
            "SNAP dolphin 2026-12-09_000003 1 1 1 - 2",
            "SNAP dolphin 2026-12-09_000004 1 1 1 -",
            "SNAP dolphin 2026-12-09_000005 1 1 1 two words 0",
            "GAME dolphin RMCE save 1 1 /x Mario",
            "SNAP dolphin 2026-12-09_222144 1796872904 1 1 2609b 0",
            "SNAP dol\$(id) 2026-12-09_000006 1 1 1 - 0",
            "SNAP dolphin 2026-12-09_000007 99999999999999999999 1 1 - 0",
        ).joinToString("\n")
        val list = SnapshotListParser.parse(text)
        assertEquals(listOf("2026-12-09_222144"), list.snapshots.map { it.id })
        assertEquals((2..15).toList(), list.skipped.map { it.number })
        assertEquals("emulator id '../etc'", list.skipped[0].reason)
        assertEquals("snapshot id '../../data'", list.skipped[1].reason)
        assertEquals("states '2'", list.skipped[7].reason)
        assertEquals("7 fields, not 8", list.skipped[8].reason)
        assertEquals("not a SNAP line", list.skipped[10].reason)
        assertEquals("snapshot listed twice", list.skipped[11].reason)
    }

    @Test
    fun `a version that isn't short printable text is dropped, not the snapshot`() {
        val long = "v".repeat(65)
        val list = SnapshotListParser.parse("SNAP dolphin a 1 1 1 $long 0\nSNAP dolphin b 1 1 1 1.0\u0007 0\nSNAP dolphin c 1 1 1 ü 0\n")
        assertEquals(listOf("a", "b", "c"), list.snapshots.map { it.id })
        assertTrue(list.snapshots.all { it.emulatorVersion == null })
    }

    @Test
    fun `a list longer than SaveScript ever writes stops at the cap`() {
        val text = (0..SnapshotListParser.MAX_SNAPSHOTS).joinToString("\n") { "SNAP dolphin s$it 1 1 1 - 0" }
        val list = SnapshotListParser.parse(text)
        assertEquals(SnapshotListParser.MAX_SNAPSHOTS, list.snapshots.size)
        assertEquals(1, list.skipped.size)
    }

    @Test
    fun `snapshots sort newest first within each emulator`() {
        val list = SnapshotListParser.parse(
            "SNAP dolphin a 100 1 1 - 0\nSNAP dolphin c 300 1 1 - 0\nSNAP psp x 50 1 1 - 0\nSNAP dolphin b 300 1 1 - 0\n",
        )
        val sorted = byEmulator(list.snapshots)
        assertEquals(listOf("dolphin", "psp"), sorted.keys.toList())
        // The same time: the later id first.
        assertEquals(listOf("c", "b", "a"), sorted.getValue("dolphin").map { it.id })
    }

    @Test
    fun `app backup lines are read apart from the snapshots, not skipped as junk`() {
        val list = SnapshotListParser.parse(
            """
            SNAP dolphin 2026-12-09_222144 1796872904 28648292 186 2609b 0
            APP gamehub.lite 2026-12-13_101500 1796990000 1300000000 5.1.2 split
            APP gamehub.lite 2026-12-12_090000 1796900000 1200000000 5.1.1 -
            APP org.ppsspp.ppsspp 2026-12-13_110000 0 5000 - debuggable,newflag
            APP ../evil 2026-12-13_110000 0 5000 - -
            APP a.b 2026-12-13_110000 0 5000 -
            APP gamehub.lite 2026-12-13_101500 1796990000 1300000000 5.1.2 split
            """.trimIndent(),
        )
        assertEquals(listOf("dolphin"), list.snapshots.map { it.emulator })
        assertEquals(
            listOf(
                AppBackup("gamehub.lite", "2026-12-13_101500", 1_796_990_000, 1_300_000_000, "5.1.2", setOf(AppFlag.SPLIT)),
                AppBackup("gamehub.lite", "2026-12-12_090000", 1_796_900_000, 1_200_000_000, "5.1.1"),
                AppBackup("org.ppsspp.ppsspp", "2026-12-13_110000", 0, 5_000, null, setOf(AppFlag.DEBUGGABLE)),
            ),
            list.appBackups,
        )
        // A bad package, a short line and a second line for the same backup.
        assertEquals(listOf(5, 6, 7), list.skipped.map { it.number })
    }
}
