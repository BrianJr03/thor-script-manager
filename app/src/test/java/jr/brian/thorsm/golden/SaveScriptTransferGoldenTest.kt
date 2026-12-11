package jr.brian.thorsm.golden

import jr.brian.thorsm.data.snapshots.ExportRequest
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.data.snapshots.ImportRequest
import jr.brian.thorsm.data.snapshots.ImportedSnapshot
import jr.brian.thorsm.data.snapshots.TransferErrorCode
import jr.brian.thorsm.data.snapshots.TransferKind
import jr.brian.thorsm.data.snapshots.TransferResult
import jr.brian.thorsm.data.snapshots.TransferResultParser
import jr.brian.thorsm.data.snapshots.TransferState
import jr.brian.thorsm.ui.snapshots.ImportFlow
import jr.brian.thorsm.ui.snapshots.ImportPlanState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * savescript_transfer.txt as save-script #78's `export` and `import` write it (its test harness: Eden on one device,
 * Eden Nightly with two profiles on the other), parsed and pinned to checked-in snapshots, then walked through Import.
 */
class SaveScriptTransferGoldenTest {
    private val file = "/sdcard/Download/eden_2026-12-11_070940.savescript.tar"
    private val guest = "11111111111111112222222222222222"

    @Test
    fun `every transfer file reads the same as last time`() {
        NAMES.forEach { name -> Golden.check("$DIR/$name.golden", describe(parse(name))) }
    }

    @Test
    fun `an export names its file under Download, and answers its request`() {
        val export = parse("export_done")
        assertTrue(export.succeeded)
        assertTrue(export.isExportOf(ExportRequest("eden", "2026-12-11_070940")))
        assertEquals("/sdcard/Download/SaveScript-export/eden_2026-12-11_070940.savescript.tar", export.file?.path)
    }

    @Test
    fun `plans SaveScript would refuse still list what they found`() {
        val needsAs = parse("import_plan_needs_as")
        assertEquals(TransferState.PLAN, needsAs.state)
        assertEquals(TransferErrorCode.NEEDS_AS, needsAs.error?.known)
        assertEquals(listOf("eden_nightly"), needsAs.candidates.map { it.emulator })
        assertTrue(needsAs.isImportOf(ImportRequest(file)))
        val needsProfile = parse("import_plan_needs_profile")
        assertEquals(TransferErrorCode.NEEDS_PROFILE, needsProfile.error?.known)
        assertEquals(2, needsProfile.profiles.size)
        assertEquals(1, needsProfile.games.size)
    }

    @Test
    fun `Import walks the real answers to the run SaveScript took`() {
        val picked = ImportFlow().withFiles(emptyList()).pickingFile(ImportFile(file.substringAfterLast('/'), file, 7168, 1, false))
        // No AS: SaveScript asks for the related app, which is picked, then planned again with it.
        val first = picked.withPlan(ImportRequest(file), ready("import_plan_needs_as"))
        assertEquals("eden_nightly", first.target)
        assertNull(first.blockingError)
        assertTrue(first.needsReplan)
        val withAs = ImportRequest(file, target = "eden_nightly")
        assertEquals(withAs, first.planRequest())
        // With AS: two profiles, one to pick; needs-profile only asks for it.
        val second = first.copy(plan = ImportPlanState.Loading).withPlan(withAs, ready("import_plan_needs_profile"))
        assertFalse(second.needsReplan)
        assertNull(second.blockingError)
        assertTrue(second.needsProfile)
        assertFalse(second.canImport)
        val chosen = second.pickingProfile(guest)
        assertTrue(chosen.canImport)
        assertEquals(ImportRequest(file, "eden_nightly", guest), chosen.request())
        // The run's answer: done with the new snapshot, or failed with the reason.
        val done = parse("import_done")
        assertTrue(done.succeeded && done.isImportOf(chosen.request()!!))
        assertEquals(ImportedSnapshot("eden_nightly", "2026-12-11_070940-imported"), done.imported)
        assertEquals(TransferErrorCode.EXISTS, parse("import_failed_exists").error?.known)
        assertEquals(TransferErrorCode.BAD_PROFILE, parse("import_failed_bad_profile").error?.known)
        assertTrue(parse("import_failed_exists").answers(TransferKind.IMPORT, plan = false, since = 0))
    }

    private fun ready(name: String) = ImportPlanState.Ready(parse(name))

    private fun parse(name: String): TransferResult = requireNotNull(TransferResultParser.parse(File("$INPUT/$name.txt").readText())) { name }

    private fun describe(r: TransferResult): String = buildString {
        appendLine("kind=${r.kind.word} state=${r.state.word} version=${r.version}")
        r.file?.let { appendLine("file ${it.path} ${it.bytes}") }
        r.source?.let { appendLine("source $it") }
        r.targets.forEach { appendLine("target ${it.emulator} ${it.state.word}") }
        r.profiles.forEach { appendLine("profile ${it.id} ${it.name}") }
        r.games.forEach { appendLine("game ${it.key} ${it.name}") }
        r.imported?.let { appendLine("new ${it.emulator} ${it.id}") }
        r.error?.let { appendLine("error ${it.code} (${it.known}): ${it.message}") }
        appendLine("succeeded=${r.succeeded} candidates=${r.candidates.map { it.emulator }}")
    }

    private companion object {
        const val DIR = "savescript/transfer"
        const val INPUT = "src/test/resources/golden/$DIR"
        val NAMES = listOf(
            "export_done", "import_plan_needs_as", "import_plan_needs_profile", "import_failed_bad_profile", "import_done", "import_failed_exists",
        )
    }
}
