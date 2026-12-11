package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** savescript_transfer.txt as the contract with save-script #78 describes it, and the request files ThorSM writes. */
class TransferResultParserTest {
    private val plan = """
        TRANSFER	1796953105	0.1.6	import	plan
        SRC	eden	dev.eden.eden_emulator	2026-12-09_222144	1796872904	0.1.6
        TARGET	eden	refused
        TARGET	eden_nightly	needs-as
        TARGET	eden_stable	ok
        PROFILE	0123456789ABCDEF0123456789ABCDEF	Brian
        PROFILE	FEDCBA9876543210FEDCBA9876543210	-
        GAME	0100F2C0115B6000	Tears of the Kingdom
        GAME	010028600EBDA000	-
    """.trimIndent() + "\n"

    @Test
    fun `an import plan lists the source, targets, profiles and games`() {
        val result = parse(plan)
        assertEquals(1_796_953_105L, result.time)
        assertEquals("0.1.6", result.version)
        assertEquals(TransferKind.IMPORT, result.kind)
        assertEquals(TransferState.PLAN, result.state)
        assertEquals(ImportSource("eden", "dev.eden.eden_emulator", "2026-12-09_222144", 1_796_872_904, "0.1.6"), result.source)
        assertEquals(3, result.targets.size)
        // Refused ones are left out; the same app first.
        assertEquals(listOf("eden_stable", "eden_nightly"), result.candidates.map { it.emulator })
        assertEquals(listOf(ImportProfile("0123456789ABCDEF0123456789ABCDEF", "Brian"), ImportProfile("FEDCBA9876543210FEDCBA9876543210", null)), result.profiles)
        assertEquals(listOf(ImportGame("0100F2C0115B6000", "Tears of the Kingdom"), ImportGame("010028600EBDA000", null)), result.games)
        assertNull(result.error)
        assertNull(result.imported)
        assertFalse(result.succeeded)
    }

    @Test
    fun `a done import names the snapshot it added`() {
        val result = parse(plan.replace("import\tplan", "import\tdone") + "NEW\teden_nightly\t2026-12-09_222144-imported2\n")
        assertEquals(TransferState.DONE, result.state)
        assertEquals(ImportedSnapshot("eden_nightly", "2026-12-09_222144-imported2"), result.imported)
        assertTrue(result.succeeded)
    }

    @Test
    fun `an import's answer echoes the request's file`() {
        val path = "/sdcard/Download/SaveScript-export/eden_2026-12-09_222144.savescript.tar"
        val result = parse(plan + "FILE\t$path\t28650000\n")
        assertTrue(result.isImportOf(ImportRequest(path)))
        assertTrue(result.isImportOf(ImportRequest(path, target = "eden_nightly")))
        assertFalse(result.isImportOf(ImportRequest("/sdcard/Download/other.savescript.tar")))
        // A version that doesn't echo it is trusted on time and kind alone.
        assertTrue(parse(plan).isImportOf(ImportRequest("/sdcard/Download/other.savescript.tar")))
    }

    @Test
    fun `an export names its file and size`() {
        val result = parse("TRANSFER\t1796953105\t0.1.6\texport\tdone\nFILE\t/sdcard/Download/SaveScript-export/dolphin_2026-12-09_222144.savescript.tar\t28650000\n")
        assertEquals(TransferKind.EXPORT, result.kind)
        assertEquals(ExportedFile("/sdcard/Download/SaveScript-export/dolphin_2026-12-09_222144.savescript.tar", 28_650_000), result.file)
        assertTrue(result.succeeded)
        assertTrue(result.isExportOf(ExportRequest("dolphin", "2026-12-09_222144")))
        assertFalse(result.isExportOf(ExportRequest("dolphin", "2026-12-08_190210")))
    }

    @Test
    fun `every error code maps to its own string, and a new one keeps SaveScript's words`() {
        // Every code in savescript_transfer.sh's header (save-script #78).
        val codes = mapOf(
            "bad-args" to R.string.snapshots_transfer_error_bad_args,
            "busy" to R.string.snapshots_transfer_error_busy,
            "not-found" to R.string.snapshots_transfer_error_not_found,
            "bad-snapshot" to R.string.snapshots_transfer_error_bad_snapshot,
            "no-tar" to R.string.snapshots_transfer_error_no_tar,
            "no-space" to R.string.snapshots_transfer_error_no_space,
            "write-failed" to R.string.snapshots_transfer_error_write_failed,
            "bad-file" to R.string.snapshots_transfer_error_bad_file,
            "bad-header" to R.string.snapshots_transfer_error_bad_header,
            "newer-format" to R.string.snapshots_transfer_error_newer_format,
            "damaged" to R.string.snapshots_transfer_error_damaged,
            "no-target" to R.string.snapshots_transfer_error_no_target,
            "needs-as" to R.string.snapshots_transfer_error_needs_as,
            "app-mismatch" to R.string.snapshots_transfer_error_app_mismatch,
            "paths-differ" to R.string.snapshots_transfer_error_paths_differ,
            "needs-profile" to R.string.snapshots_transfer_error_needs_profile,
            "no-profile" to R.string.snapshots_transfer_error_no_profile,
            "bad-profile" to R.string.snapshots_transfer_error_bad_profile,
            "profile-clash" to R.string.snapshots_transfer_error_profile_clash,
            "exists" to R.string.snapshots_transfer_error_exists,
        )
        assertEquals(codes.size, codes.values.toSet().size)
        codes.forEach { (code, res) ->
            val result = parse("TRANSFER\t1\t0.1.6\timport\tfailed\nERROR\t$code\tsome words\there\n")
            assertEquals(TransferState.FAILED, result.state)
            assertEquals(TransferError(code, "some words\there"), result.error)
            assertEquals(code, res, result.error?.known?.messageRes)
            assertFalse(result.succeeded)
        }
        assertEquals(TransferErrorCode.entries.size, codes.size)
        val unknown = parse("TRANSFER\t1\t0.1.7\texport\tfailed\nERROR\tcosmic-ray\tbit flipped\n").error
        assertNull(unknown?.known)
        assertEquals("bit flipped", unknown?.message)
    }

    @Test
    fun `CR line ends, unknown records and short lines are skipped`() {
        val text = plan.replace("\n", "\r\n") + "FUTURE\tthing\r\nTARGET\tlonely\r\nTARGET\tx\tmaybe\r\nGAME\r\nNEW\tonly-one\r\n"
        val result = parse(text)
        assertEquals(TransferState.PLAN, result.state)
        assertEquals(3, result.targets.size)
        assertEquals(2, result.games.size)
        assertEquals("0.1.6", result.source?.savescriptVersion)
        assertNull(result.imported)
    }

    @Test
    fun `not a transfer file`() {
        assertNull(TransferResultParser.parse(""))
        assertNull(TransferResultParser.parse("MOVE\t1\t0.1.6\tplan\n"))
        assertNull(TransferResultParser.parse("TRANSFER\t1\t0.1.6\tsideways\tplan\n"))
        assertNull(TransferResultParser.parse("TRANSFER\t1\t0.1.6\timport\tmaybe\n"))
        assertNull(TransferResultParser.parse("TRANSFER\t1\t0.1.6\timport\n"))
    }

    @Test
    fun `an answer counts only for its own kind, run and time`() {
        val result = parse(plan)
        assertTrue(result.answers(TransferKind.IMPORT, plan = true, since = 1_796_953_100))
        // A clock tick either way is fine; an older file is a former answer.
        assertTrue(result.answers(TransferKind.IMPORT, plan = true, since = 1_796_953_105 + TransferResult.CLOCK_SLACK_S))
        assertFalse(result.answers(TransferKind.IMPORT, plan = true, since = 1_796_953_200))
        assertFalse(result.answers(TransferKind.IMPORT, plan = false, since = 0))
        assertFalse(result.answers(TransferKind.EXPORT, plan = true, since = 0))
        // A failure answers a plan or a run.
        val failed = result.copy(state = TransferState.FAILED)
        assertTrue(failed.answers(TransferKind.IMPORT, plan = false, since = 0))
        assertTrue(failed.answers(TransferKind.IMPORT, plan = true, since = 0))
    }

    @Test
    fun `request files are tab separated, and refuse what they can't carry`() {
        assertEquals("SRC\tdolphin\t2026-12-09_222144\n", ExportRequest("dolphin", "2026-12-09_222144").requestText())
        assertEquals("dolphin_2026-12-09_222144.savescript.tar", ExportRequest("dolphin", "2026-12-09_222144").fileName)
        assertNull(ExportRequest("dolphin", "x'; reboot").requestText())
        assertNull(ExportRequest("../x", "1").requestText())

        val file = "/sdcard/Download/Sent from Pixel/dolphin_2026-12-09_222144.savescript.tar"
        assertEquals("FILE\t$file\n", ImportRequest(file).requestText())
        assertEquals(
            "FILE\t$file\nAS\teden_nightly\nPROFILE\t0123456789ABCDEF0123456789ABCDEF\n",
            ImportRequest(file, "eden_nightly", "0123456789ABCDEF0123456789ABCDEF").requestText(),
        )
        assertNull(ImportRequest("relative/x.savescript.tar").requestText())
        assertNull(ImportRequest("/sdcard/Download/x.zip").requestText())
        assertNull(ImportRequest("/sdcard/Download/a\tb.savescript.tar").requestText())
        assertNull(ImportRequest("/sdcard/Download/a\nb.savescript.tar").requestText())
        assertNull(ImportRequest("/sdcard/Download/../../data/x.savescript.tar").requestText())
        assertNull(ImportRequest(file, target = "eden; rm").requestText())
    }

    @Test
    fun `imported snapshots are known by their header, else by their id`() {
        assertTrue(isImportedId("2026-12-09_222144-imported"))
        assertTrue(isImportedId("2026-12-09_222144-imported2"))
        assertTrue(isImportedId("2026-12-09_222144-imported13"))
        assertFalse(isImportedId("2026-12-09_222144"))
        assertFalse(isImportedId("2026-12-09_222144-imported-x"))
        val byId = Snapshot("dolphin", "2026-12-09_222144-imported", 1, 1, 1, null, states = false)
        assertTrue(byId.imported)
        assertTrue(byId.copy(id = "2026-12-09_222144", reason = SnapshotReason.IMPORTED).imported)
        // A header that says otherwise wins over the id.
        assertFalse(byId.copy(reason = SnapshotReason.MANUAL).imported)
    }

    private fun parse(text: String): TransferResult = requireNotNull(TransferResultParser.parse(text))
}
