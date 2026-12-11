package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.data.snapshots.ImportProfile
import jr.brian.thorsm.data.snapshots.ImportRequest
import jr.brian.thorsm.data.snapshots.ImportSource
import jr.brian.thorsm.data.snapshots.ImportTarget
import jr.brian.thorsm.data.snapshots.ImportTargetState
import jr.brian.thorsm.data.snapshots.TransferError
import jr.brian.thorsm.data.snapshots.TransferKind
import jr.brian.thorsm.data.snapshots.TransferResult
import jr.brian.thorsm.data.snapshots.TransferState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Import's steps as pure changes: pick a file, the app it goes to and the Eden profile, and back. */
class ExportImportTest {
    private val file = ImportFile("eden_2026-12-09_222144.savescript.tar", "/sdcard/Download/eden_2026-12-09_222144.savescript.tar", 10, 1, false)
    private val plan = TransferResult(
        1, "0.1.6", TransferKind.IMPORT, TransferState.PLAN,
        source = ImportSource("eden", "dev.eden.eden_emulator", "2026-12-09_222144", 1, "0.1.6"),
    )
    private val profiles = listOf(ImportProfile("A".repeat(32), "Brian"), ImportProfile("B".repeat(32), null))

    private fun ready(vararg targets: Pair<String, ImportTargetState>, profiles: List<ImportProfile> = emptyList(), error: TransferError? = null) =
        ImportPlanState.Ready(plan.copy(targets = targets.map { ImportTarget(it.first, it.second) }, profiles = profiles, error = error))

    private val picked = ImportFlow().withFiles(listOf(file)).pickingFile(file)

    @Test
    fun `the same app is picked on its own, and a single profile too`() {
        val flow = picked.withPlan(ImportRequest(file.path), ready("eden" to ImportTargetState.OK, profiles = profiles.take(1)))
        assertEquals(ImportStep.REVIEW, flow.step)
        assertEquals("eden", flow.target)
        assertEquals("A".repeat(32), flow.profile)
        assertFalse(flow.needsReplan)
        assertTrue(flow.canImport)
        assertEquals(ImportRequest(file.path, profile = "A".repeat(32)), flow.request())
    }

    @Test
    fun `a related app is named in the request, and the plan is made again for it`() {
        val flow = picked.withPlan(
            ImportRequest(file.path),
            ready("eden_nightly" to ImportTargetState.NEEDS_AS, error = TransferError("needs-as", "")),
        )
        assertEquals("eden_nightly", flow.target)
        // The plan was made without AS: it has to be made again before Import.
        assertTrue(flow.needsReplan)
        assertFalse(flow.canImport)
        // Needs-as only asks for the pick the review makes.
        assertNull(flow.blockingError)
        assertEquals(ImportRequest(file.path, target = "eden_nightly"), flow.planRequest())
        val again = flow.copy(plan = ImportPlanState.Loading).withPlan(flow.planRequest()!!, ready("eden_nightly" to ImportTargetState.OK, profiles = profiles))
        assertFalse(again.needsReplan)
        assertTrue(again.needsProfile)
        assertFalse(again.canImport)
        // The plan's needs-profile asks only for the choice the review offers.
        val needsProfile = again.copy(plan = ready("eden_nightly" to ImportTargetState.OK, profiles = profiles, error = TransferError("needs-profile", "")))
        assertNull(needsProfile.blockingError)
        val chosen = needsProfile.pickingProfile("B".repeat(32))
        assertTrue(chosen.canImport)
        assertEquals(ImportRequest(file.path, "eden_nightly", "B".repeat(32)), chosen.request())
        assertSame(chosen, chosen.pickingProfile("not one"))
    }

    @Test
    fun `with a choice of apps the same one goes first, and picking another makes the plan again`() {
        val flow = picked.withPlan(ImportRequest(file.path), ready("eden" to ImportTargetState.OK, "eden_nightly" to ImportTargetState.NEEDS_AS))
        assertEquals("eden", flow.target)
        assertTrue(flow.canImport)
        val other = flow.pickingTarget("eden_nightly")
        assertEquals(ImportPlanState.Loading, other.plan)
        assertEquals(listOf("eden", "eden_nightly"), other.candidates.map { it.emulator })
        assertEquals(ImportRequest(file.path, target = "eden_nightly"), other.planRequest())
        // An answer for the old choice is ignored.
        assertSame(other, other.withPlan(ImportRequest(file.path), ready("eden" to ImportTargetState.OK)))
        assertSame(flow, flow.pickingTarget("citra"))
    }

    @Test
    fun `nowhere to go, or another error, blocks the import`() {
        val nowhere = picked.withPlan(ImportRequest(file.path), ready("eden" to ImportTargetState.REFUSED, error = TransferError("no-target", "")))
        assertNull(nowhere.target)
        assertEquals("no-target", nowhere.blockingError?.code)
        val mismatch = picked.withPlan(ImportRequest(file.path), ready("eden" to ImportTargetState.OK, error = TransferError("app-mismatch", "")))
        assertEquals("app-mismatch", mismatch.blockingError?.code)
        assertFalse(mismatch.canImport)
        assertFalse(nowhere.canImport)
        val newer = picked.withPlan(ImportRequest(file.path), ready("eden" to ImportTargetState.OK, error = TransferError("newer-format", "")))
        assertEquals("newer-format", newer.blockingError?.code)
        assertFalse(newer.canImport)
        val failed = picked.withPlan(ImportRequest(file.path), ImportPlanState.Failed(UiText.Raw("no")))
        assertFalse(failed.canImport)
    }

    @Test
    fun `B goes from the review to the files, then closes`() {
        val back = picked.back()!!
        assertEquals(ImportStep.FILE, back.step)
        assertEquals(ImportFiles.Ready(listOf(file)), back.files)
        assertNull(back.back())
    }

    @Test
    fun `reasons, file names and a refused restore`() {
        assertEquals(UiText.Res(R.string.snapshots_transfer_error_no_space), transferReason(TransferError("no-space", "full")))
        assertEquals(UiText.Res(R.string.snapshots_transfer_error_other, listOf("full")), transferReason(TransferError("cosmic", "full")))
        assertEquals("gamehub_lite", exportFileEmulator("gamehub_lite_2026-12-10_201500.savescript.tar"))
        assertEquals("dolphin", exportFileEmulator("dolphin_2026-12-09_222144-imported.savescript.tar"))
        assertNull(exportFileEmulator("mysave.savescript.tar"))
        val refused = CommandOutcome.Failed("v", SaveScriptCommands.RESTORE, UiText.Raw("restore failed: needs-move: the container of virtual_containers/7281:AppData/Roaming/Balatro is gone (7281), nothing changed"))
        assertTrue(restoreNeedsMove(refused))
        assertFalse(restoreNeedsMove(refused.copy(message = UiText.Raw("restore: failed"))))
        // The token, not the word: and only for a restore.
        assertFalse(restoreNeedsMove(refused.copy(message = UiText.Raw("restore failed: copy needs-move later"))))
        assertFalse(restoreNeedsMove(refused.copy(command = SaveScriptCommands.MOVE)))
        assertFalse(restoreNeedsMove(null))
    }
}
