package jr.brian.thorsm.data.snapshots

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A snapshot's `.meta` header, read as data: what SaveScript writes, and what a changed file could say instead. */
class SnapshotMetaParserTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val dolphin = Snapshot("dolphin", "2026-12-09_222144", 1_796_872_904, 28_648_292, 186, "2609b", states = false)

    @Test
    fun `reads the reason and games of a real header`() {
        val meta = SnapshotMetaParser.parse(DOLPHIN_META)
        assertEquals("2026-12-09_222144", meta.id)
        assertEquals("dolphin", meta.emulator)
        assertEquals(SnapshotReason.MANUAL, meta.reason)
        assertEquals(SnapshotGames.Chosen(listOf("_shared", "RMCE", "SMNE", "STKE")), meta.games)
        assertTrue(meta.belongsTo(dolphin))
        val merged = withMeta(dolphin, meta)
        assertEquals(SnapshotReason.MANUAL, merged.reason)
        assertFalse(merged.preRestore)
    }

    @Test
    fun `a pre-restore header holds everything`() {
        val meta = SnapshotMetaParser.parse("id=2026-12-09_224045-prerestore\nemu=peanuts\ngames=*\nreason=prerestore\nmanifest:\n")
        assertSame(SnapshotGames.Everything, meta.games)
        assertEquals(SnapshotReason.PRERESTORE, meta.reason)
        val pre = Snapshot("peanuts", "2026-12-09_224045-prerestore", 1, 1, 1, null, states = false)
        assertTrue(withMeta(pre, meta).preRestore)
    }

    @Test
    fun `nothing after the manifest line counts`() {
        val meta = SnapshotMetaParser.parse("id=a\nmanifest:\nreason=close\ngames=RMCE\n")
        assertNull(meta.reason)
        assertNull(meta.games)
    }

    @Test
    fun `the first line for a key wins, like meta_field`() {
        val meta = SnapshotMetaParser.parse("reason=close\nreason=prerestore\ngames=RMCE\ngames=*\n")
        assertEquals(SnapshotReason.CLOSE, meta.reason)
        assertEquals(SnapshotGames.Chosen(listOf("RMCE")), meta.games)
    }

    @Test
    fun `a reason SaveScript doesn't write is no reason`() {
        listOf("reason=", "reason=Manual", "reason=manual ", "reason=restore", "reason=close\u0000").forEach {
            assertNull(it, SnapshotMetaParser.parse(it).reason)
        }
        assertEquals(SnapshotReason.INTERVAL, SnapshotMetaParser.parse("reason=interval\r\n").reason)
    }

    @Test
    fun `games keep only keys a games line can hold, once each`() {
        val meta = SnapshotMetaParser.parse("games=RMCE||SMNE|*|bad\tkey|RMCE|${"k".repeat(300)}|Mario Kart Wii (USA)\n")
        assertEquals(SnapshotGames.Chosen(listOf("RMCE", "SMNE", "Mario Kart Wii (USA)")), meta.games)
        assertNull(SnapshotMetaParser.parse("games=").games)
        assertNull(SnapshotMetaParser.parse("games=||").games)
    }

    @Test
    fun `at most MAX_GAMES keys are kept`() {
        val keys = (0..SnapshotMetaParser.MAX_GAMES + 10).joinToString("|") { "g$it" }
        val games = SnapshotMetaParser.parse("games=$keys\n").games as SnapshotGames.Chosen
        assertEquals(SnapshotMetaParser.MAX_GAMES, games.keys.size)
    }

    @Test
    fun `garbage gives an empty header, not a crash`() {
        listOf("", "\n\n", "manifest:", "=x\n==\nreason\n", "\u0000\u0001ÿ", "ID=a\nREASON=close\n", "re ason=close\n").forEach {
            assertEquals(it, SnapshotMeta(null, null, null, null), SnapshotMetaParser.parse(it))
        }
    }

    @Test
    fun `overlong lines and lines past the header limit are ignored`() {
        val long = "games=" + "x".repeat(SnapshotMetaParser.MAX_LINE_CHARS)
        assertNull(SnapshotMetaParser.parse("$long\n").games)
        val late = "x=1\n".repeat(SnapshotMetaParser.MAX_HEADER_LINES) + "reason=close\n"
        assertNull(SnapshotMetaParser.parse(late).reason)
    }

    @Test
    fun `a header naming another snapshot or emulator is left out`() {
        val other = SnapshotMetaParser.parse("id=2026-01-01_000000\nemu=dolphin\nreason=close\ngames=RMCE\n")
        assertFalse(other.belongsTo(dolphin))
        assertEquals(dolphin, withMeta(dolphin, other))
        val otherEmulator = SnapshotMetaParser.parse("id=2026-12-09_222144\nemu=ppsspp\nreason=close\n")
        assertEquals(dolphin, withMeta(dolphin, otherEmulator))
        // An id that isn't valid can never be the snapshot's.
        assertEquals(dolphin, withMeta(dolphin, SnapshotMetaParser.parse("id=../2026-12-09_222144\nreason=close\n")))
        // A header that doesn't say which it is still counts.
        assertEquals(SnapshotReason.CLOSE, withMeta(dolphin, SnapshotMetaParser.parse("reason=close\n")).reason)
        assertEquals(dolphin, withMeta(dolphin, null))
    }

    @Test
    fun `readHeader reads the start of the file, and nothing for a missing one`() {
        val file = File(tmp.root, "a.meta")
        file.writeText(DOLPHIN_META + "0\t-\t-\t-\t-\t-\tGC/USA/Card A/x.gci\n".repeat(5_000))
        val header = SnapshotMetaParser.readHeader(file)!!
        assertTrue(header.length <= SnapshotMetaParser.MAX_HEADER_BYTES)
        assertEquals(SnapshotReason.MANUAL, SnapshotMetaParser.parse(header).reason)
        assertNull(SnapshotMetaParser.readHeader(File(tmp.root, "missing.meta")))
        assertNull(SnapshotMetaParser.readHeader(tmp.root))
    }

    private companion object {
        val DOLPHIN_META = """
            id=2026-12-09_222144
            emu=dolphin
            package=org.dolphinemu.dolphinemu
            time=1796872904
            bytes=28648292
            files=186
            version=2609b
            states=0
            games=_shared|RMCE|SMNE|STKE
            format=tgz
            reason=manual
            ctl=0.1.4
            manifest:
            24640	1796848218	-	-	-	-	Android/data/org.dolphinemu.dolphinemu/files/GC/USA/Card A/01-GM4E-MarioKart Double Dash!!.gci
        """.trimIndent() + "\n"
    }
}
