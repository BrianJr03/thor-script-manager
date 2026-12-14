package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.Busy
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.snapshots.CopyRequest
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.data.snapshots.ImportRequest
import jr.brian.thorsm.data.snapshots.ImportSource
import jr.brian.thorsm.data.snapshots.ImportTarget
import jr.brian.thorsm.data.snapshots.ImportTargetState
import jr.brian.thorsm.data.snapshots.TransferError
import jr.brian.thorsm.data.snapshots.TransferKind
import jr.brian.thorsm.data.snapshots.TransferResult
import jr.brian.thorsm.data.snapshots.TransferState
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotGames
import jr.brian.thorsm.data.snapshots.SnapshotReason
import jr.brian.thorsm.data.snapshots.SnapshotsData
import jr.brian.thorsm.data.snapshots.SnapshotsRead
import jr.brian.thorsm.ui.tools.WatchedEmulator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The snapshot browser's flows, as the ViewModel runs them: list, emulator, snapshot, confirm, restore, and back. */
@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotsControllerTest {
    private val dolphinNew = Snapshot("dolphin", "2026-12-09_222144", 1_796_872_904, 28_648_292, 186, "2609b", false, SnapshotReason.MANUAL, SnapshotGames.Chosen(listOf("_shared", "RMCE")))
    private val dolphinOld = Snapshot("dolphin", "2026-12-08_190210", 1_796_756_530, 2_996_896, 12, "2609b", true, SnapshotReason.CLOSE)
    private val peanuts = Snapshot("peanuts", "2026-12-09_222152", 1_796_872_912, 2_306, 2, "0.1.11", false)
    private val other = Snapshot("aethersx2", "2026-12-01_120000", 1_796_000_000, 8_650_752, 1, null, false)
    private val data = SnapshotsData(
        listed = true,
        snapshots = listOf(dolphinOld, dolphinNew, peanuts, other),
        gameNames = mapOf("dolphin" to mapOf("RMCE" to "Mario Kart Wii")),
    )

    @Test
    fun `the last list is read for the version, without making it, emulators by name`() = withController { controller, source, _ ->
        val state = controller.state.value
        assertTrue(state.available)
        assertTrue(state.listed)
        assertFalse(state.open)
        assertTrue(source.refreshes.isEmpty())
        // By name; one with no line in the settings by its id.
        assertEquals(listOf("aethersx2", "dolphin", "peanuts"), state.emulators.map { it.id })
        assertEquals(4, state.total)
        assertEquals(peanuts, state.newest)
        assertEquals("Mario Kart Wii", state.emulators[1].gameNames["RMCE"])
    }

    @Test
    fun `opening makes the list again, showing the last one meanwhile`() = withController { controller, source, _ ->
        val made = CompletableDeferred<Unit>()
        source.refreshGate = made
        controller.onIntent(SnapshotsIntent.Open)
        assertTrue(controller.state.value.open)
        assertTrue(controller.state.value.loading)
        assertEquals(3, controller.state.value.emulators.size)
        // A second press while it's being made does nothing.
        controller.onIntent(SnapshotsIntent.Refresh)
        source.data = data.copy(snapshots = data.snapshots - other)
        made.complete(Unit)
        assertEquals(listOf("v0.1.4" to false), source.refreshes)
        assertFalse(controller.state.value.loading)
        assertEquals(listOf("dolphin", "peanuts"), controller.state.value.emulators.map { it.id })
    }

    @Test
    fun `an emulator opens its snapshots, newest first, and the bottom screen follows focus`() = withController { controller, _, focus ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.PaneShown(true))
        assertEquals(SnapshotsPanelState(SnapshotsStep.EMULATORS, emulator = null, focused = null), focus.panel.value)
        controller.onIntent(SnapshotsIntent.FocusEmulator("dolphin"))
        assertEquals("dolphin", focus.panel.value?.emulator?.id)
        controller.onIntent(SnapshotsIntent.SelectEmulator("dolphin"))
        val state = controller.state.value
        assertEquals(SnapshotsStep.SNAPSHOTS, state.step)
        assertEquals(listOf(dolphinNew, dolphinOld), state.selected?.snapshots)
        controller.onIntent(SnapshotsIntent.FocusSnapshot(dolphinOld.id))
        assertEquals(SnapshotsPanelState(SnapshotsStep.SNAPSHOTS, state.selected, dolphinOld, exportable = true), focus.panel.value)
        assertEquals(dolphinOld, controller.state.value.focused)
        // Another section: the bottom screen goes back to the panel.
        controller.onIntent(SnapshotsIntent.PaneShown(false))
        assertNull(focus.panel.value)
        // An emulator with no snapshots opens nothing.
        controller.onIntent(SnapshotsIntent.Back)
        controller.onIntent(SnapshotsIntent.SelectEmulator("ppsspp"))
        assertNull(controller.state.value.selected)
    }

    @Test
    fun `B closes the confirmation, then goes back to the emulators, then closes`() = withController { controller, _, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectEmulator("dolphin"))
        controller.onIntent(SnapshotsIntent.AskRestore(dolphinNew.id))
        assertEquals(dolphinNew, controller.state.value.confirm)
        controller.onIntent(SnapshotsIntent.Back)
        assertNull(controller.state.value.confirm)
        assertEquals("dolphin", controller.state.value.selected?.id)
        controller.onIntent(SnapshotsIntent.Back)
        assertNull(controller.state.value.selected)
        // Focus goes back to the emulator it came from.
        assertEquals("dolphin", controller.state.value.focusBack)
        controller.onIntent(SnapshotsIntent.FocusReturned)
        assertNull(controller.state.value.focusBack)
        controller.onIntent(SnapshotsIntent.Back)
        assertFalse(controller.state.value.open)
    }

    @Test
    fun `the confirmed snapshot is put back, then the list is made again quietly`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectEmulator("dolphin"))
        controller.onIntent(SnapshotsIntent.AskRestore(dolphinOld.id))
        // Cancel puts nothing back.
        controller.onIntent(SnapshotsIntent.CancelRestore)
        assertNull(controller.state.value.confirm)
        assertTrue(source.restores.isEmpty())

        val done = CompletableDeferred<Unit>()
        source.restoreGate = done
        controller.onIntent(SnapshotsIntent.AskRestore(dolphinOld.id))
        controller.onIntent(SnapshotsIntent.ConfirmRestore)
        assertNull(controller.state.value.confirm)
        assertEquals(dolphinOld, controller.state.value.restoring)
        assertFalse(controller.state.value.canRestore)
        assertEquals(listOf("v0.1.4" to dolphinOld), source.restores)
        // A second confirmation while it runs puts nothing else back.
        controller.onIntent(SnapshotsIntent.AskRestore(dolphinNew.id))
        assertNull(controller.state.value.confirm)

        done.complete(Unit)
        assertNull(controller.state.value.restoring)
        assertEquals(listOf("v0.1.4" to false, "v0.1.4" to true), source.refreshes)
        // Still on that emulator's snapshots.
        assertEquals("dolphin", controller.state.value.selected?.id)
    }

    @Test
    fun `nothing is asked or put back while a command runs or without root`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectEmulator("dolphin"))
        source.scripts.update { it.copy(busy = Busy("v0.1.4", SaveScriptCommands.BACKUP_NOW)) }
        controller.onIntent(SnapshotsIntent.AskRestore(dolphinNew.id))
        assertNull(controller.state.value.confirm)
        assertTrue(controller.state.value.busy)

        // A long run in the background (Back up now, an app backup) blocks it too.
        source.scripts.update { it.copy(busy = null, longRun = true) }
        controller.onIntent(SnapshotsIntent.AskRestore(dolphinNew.id))
        assertNull(controller.state.value.confirm)
        assertFalse(controller.state.value.canTransfer)

        source.scripts.update { it.copy(longRun = false) }
        controller.onIntent(SnapshotsIntent.AskRestore(dolphinNew.id))
        // Something started between the question and the answer.
        source.scripts.update { it.copy(rootAvailable = false) }
        controller.onIntent(SnapshotsIntent.ConfirmRestore)
        assertTrue(controller.state.value.rootMissing)
        assertNull(controller.state.value.confirm)
        assertTrue(source.restores.isEmpty())
    }

    @Test
    fun `only this version's restore result shows, and Dismiss clears it`() = withController { controller, source, _ ->
        val restore = SaveScriptCommands.restore("dolphin", dolphinOld.id)!!
        val done = CommandOutcome.Done("v0.1.4", restore, null)
        source.scripts.update { it.copy(lastOutcome = done) }
        assertEquals(done, controller.state.value.outcome)
        source.scripts.update { it.copy(lastOutcome = CommandOutcome.Done("v0.1.4", SaveScriptCommands.BACKUP_NOW, null)) }
        assertNull(controller.state.value.outcome)
        source.scripts.update { it.copy(lastOutcome = CommandOutcome.Failed("v0.1.3", restore, UiText.Raw("restore failed: x"))) }
        assertNull(controller.state.value.outcome)
        controller.onIntent(SnapshotsIntent.DismissOutcome)
        assertEquals(1, source.cleared)
    }

    @Test
    fun `another version starts over with its own list`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectEmulator("dolphin"))
        source.data = SnapshotsData(listed = true, snapshots = listOf(peanuts))
        source.scripts.update { it.copy(active = it.active.copy(activeFolder = "v0.1.3")) }
        val state = controller.state.value
        assertEquals("v0.1.3", state.folder)
        assertNull(state.selected)
        // Still open, now on the other version's emulators.
        assertTrue(state.open)
        assertEquals(listOf("peanuts"), state.emulators.map { it.id })
    }

    @Test
    fun `a new list without the open emulator goes back to the emulators`() {
        val browser = SnapshotsBrowser(folder = "v0.1.4", data = data, open = true).selecting("dolphin").asking(dolphinNew.id)
        val after = browser.withData(SnapshotsData(listed = true, snapshots = listOf(peanuts)), error = null)
        assertNull(after.selected)
        assertNull(after.confirm)
        assertEquals("dolphin", after.focusBack)
        // While it's still there, the selection and the question stay.
        val kept = browser.withData(data.copy(snapshots = listOf(dolphinNew)), error = null)
        assertEquals("dolphin", kept.selected)
        assertEquals(dolphinNew.id, kept.confirm)
    }

    @Test
    fun `the bottom screen lets go when the view model goes`() = withController { controller, _, focus ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.PaneShown(true))
        assertTrue(focus.panel.value != null)
        controller.cleared()
        assertNull(focus.panel.value)
    }

    @Test
    fun `Select exports the snapshot, closing the restore question, and shows the file`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectEmulator("dolphin"))
        controller.onIntent(SnapshotsIntent.AskRestore(dolphinNew.id))
        controller.onIntent(SnapshotsIntent.Export(dolphinNew.id))
        assertEquals(listOf(dolphinNew), source.exports)
        val state = controller.state.value
        assertNull(state.confirm)
        assertNull(state.exporting)
        assertEquals(source.exportResult, state.exportResult)
        controller.onIntent(SnapshotsIntent.DismissExport)
        assertNull(controller.state.value.exportResult)
    }

    @Test
    fun `export and import wait without root, or when the script can't`() = withController { controller, source, _ ->
        source.scripts.update { it.copy(rootAvailable = false) }
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectEmulator("dolphin"))
        controller.onIntent(SnapshotsIntent.Export(dolphinNew.id))
        controller.onIntent(SnapshotsIntent.Back)
        controller.onIntent(SnapshotsIntent.OpenImport)
        assertTrue(source.exports.isEmpty())
        assertNull(controller.state.value.import)
    }

    @Test
    fun `import finds the files, plans the picked one, and opens the new snapshot focused`() = withController { controller, source, _ ->
        val file = ImportFile("dolphin_2026-12-01_120000.savescript.tar", "/sdcard/Download/dolphin_2026-12-01_120000.savescript.tar", 9, 1, false)
        source.files = listOf(file)
        source.importPlans = { ImportPlanState.Ready(importPlan) }
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.OpenImport)
        assertEquals(ImportFiles.Ready(listOf(file)), controller.state.value.import?.files)
        controller.onIntent(SnapshotsIntent.ImportPickFile(file.path))
        assertEquals(listOf(ImportRequest(file.path)), source.planned)
        val flow = controller.state.value.import!!
        assertEquals("dolphin", flow.target)
        assertTrue(flow.canImport)

        val imported = dolphinOld.copy(id = "2026-12-01_120000-imported", time = 1_796_000_000, reason = SnapshotReason.IMPORTED)
        source.importRun = ImportRun.Done("dolphin", imported.id)
        source.data = data.copy(snapshots = data.snapshots + imported)
        controller.onIntent(SnapshotsIntent.ConfirmImport)
        assertEquals(listOf(ImportRequest(file.path)), source.imports)
        val state = controller.state.value
        assertNull(state.import)
        assertNull(state.importing)
        assertEquals(ImportResult.Done("dolphin", imported.id), state.importResult)
        assertEquals("dolphin", state.selected?.id)
        assertEquals(imported.id, state.focusSnapshot)
        assertTrue(state.selected!!.snapshot(imported.id)!!.imported)
        controller.onIntent(SnapshotsIntent.SnapshotFocusDone)
        assertNull(controller.state.value.focusSnapshot)
    }

    @Test
    fun `a related app the plan picks on its own is planned again with AS, once`() = withController { controller, source, _ ->
        val path = "/sdcard/Download/eden_2026-12-09_222144.savescript.tar"
        source.importPlans = { request ->
            // As save-script #78 answers: without AS needs-as; with it, that app is ok.
            val eden = importPlan.copy(source = importPlan.source!!.copy(emulator = "eden"))
            if (request.target == null) {
                ImportPlanState.Ready(eden.copy(targets = listOf(ImportTarget("eden_nightly", ImportTargetState.NEEDS_AS)), error = TransferError("needs-as", "")))
            } else {
                ImportPlanState.Ready(eden.copy(targets = listOf(ImportTarget("eden_nightly", ImportTargetState.OK))))
            }
        }
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.OpenImport)
        controller.onIntent(SnapshotsIntent.ImportPickDocument(pickedUri, path))
        assertEquals(listOf(ImportRequest(path), ImportRequest(path, target = "eden_nightly")), source.planned)
        assertTrue(controller.state.value.import!!.canImport)
    }

    @Test
    fun `a picked file elsewhere is copied into the export folder first, then planned`() = withController { controller, source, _ ->
        val copied = ImportFile("dolphin_2026-12-01_120000-2.savescript.tar", "/sdcard/Download/SaveScript-export/dolphin_2026-12-01_120000-2.savescript.tar", 9, 1, true)
        val gate = CompletableDeferred<Unit>()
        source.copyGate = gate
        source.copied = copied
        source.importPlans = { ImportPlanState.Ready(importPlan) }
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.OpenImport)
        controller.onIntent(SnapshotsIntent.ImportPickDocument(pickedUri, localPath = null))
        assertTrue(controller.state.value.import!!.copying)
        // A second pick while it copies does nothing.
        controller.onIntent(SnapshotsIntent.ImportPickDocument("content://other", localPath = null))
        source.files = listOf(copied)
        gate.complete(Unit)
        assertEquals(listOf(pickedUri), source.documentCopies)
        val flow = controller.state.value.import!!
        assertFalse(flow.copying)
        assertEquals(copied, flow.file)
        assertEquals(ImportFiles.Ready(listOf(copied)), flow.files)
        assertEquals(listOf(ImportRequest(copied.path)), source.planned)
    }

    @Test
    fun `a copy that fails says so and plans nothing`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.OpenImport)
        controller.onIntent(SnapshotsIntent.ImportPickDocument(pickedUri, localPath = null))
        val flow = controller.state.value.import!!
        assertFalse(flow.copying)
        assertEquals(UiText.Res(R.string.snapshots_import_copy_failed), flow.pickError)
        assertEquals(ImportStep.FILE, flow.step)
        assertTrue(source.planned.isEmpty())
        // A local file that isn't an export isn't sent either.
        controller.onIntent(SnapshotsIntent.ImportPickDocument(pickedUri, "/sdcard/Download/notes.txt"))
        assertEquals(UiText.Res(R.string.snapshots_transfer_error_bad_file), controller.state.value.import?.pickError)
        assertTrue(source.planned.isEmpty())
    }

    @Test
    fun `a failed import stays on the emulators, and B from the files goes back to Import`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.OpenImport)
        controller.onIntent(SnapshotsIntent.Back)
        assertNull(controller.state.value.import)
        assertEquals(IMPORT_FOCUS, controller.state.value.focusBack)

        val path = "/sdcard/Download/dolphin_2026-12-01_120000.savescript.tar"
        source.importPlans = { ImportPlanState.Ready(importPlan) }
        source.importRun = ImportRun.Failed(UiText.Res(R.string.snapshots_transfer_error_no_space))
        controller.onIntent(SnapshotsIntent.OpenImport)
        controller.onIntent(SnapshotsIntent.ImportPickDocument(pickedUri, path))
        controller.onIntent(SnapshotsIntent.ConfirmImport)
        val state = controller.state.value
        assertEquals(ImportResult.Failed(UiText.Res(R.string.snapshots_transfer_error_no_space)), state.importResult)
        assertNull(state.selected)
        assertEquals(IMPORT_FOCUS, state.focusBack)
    }

    private val pickedUri = "content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3D2"

    private val importPlan = TransferResult(
        Long.MAX_VALUE / 2, "0.1.6", TransferKind.IMPORT, TransferState.PLAN,
        source = ImportSource("dolphin", "org.dolphinemu.dolphinemu", "2026-12-01_120000", 1_796_000_000, "0.1.6"),
        targets = listOf(ImportTarget("dolphin", ImportTargetState.OK)),
    )

    private fun withController(block: suspend TestScope.(SnapshotsController, FakeSource, SnapshotsFocusStore) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val source = FakeSource(data)
            val focus = SnapshotsFocusStore()
            val controller = SnapshotsController(source, focus, backgroundScope, SharingStarted.Eagerly)
            block(controller, source, focus)
        }

    /** A script with version v0.1.4 active and root; refreshes and restores wait for their gates when set. */
    internal class FakeSource(var data: SnapshotsData) : SnapshotsSource {
        override val scripts = MutableStateFlow(
            ScriptSnapshot(
                loaded = true,
                rootAvailable = true,
                active = ScriptSnapshot.EMPTY_ACTIVE.copy(activeFolder = "v0.1.4"),
                profile = SaveScriptProfile,
            ),
        )
        override val restoreCommandId = SaveScriptCommands.RESTORE.id
        override val sharedKey = "_shared"
        val refreshes = mutableListOf<Pair<String, Boolean>>()
        val restores = mutableListOf<Pair<String, Snapshot>>()
        var refreshGate: CompletableDeferred<Unit>? = null
        var restoreGate: CompletableDeferred<Unit>? = null
        var cleared = 0

        override suspend fun read(folder: String): SnapshotsData = data

        override suspend fun refresh(folder: String, quiet: Boolean): SnapshotsRead {
            refreshes += folder to quiet
            refreshGate?.await()
            return SnapshotsRead(data, error = null)
        }

        override suspend fun restore(folder: String, snapshot: Snapshot): CommandOutcome? {
            restores += folder to snapshot
            restoreGate?.await()
            return CommandOutcome.Done(folder, SaveScriptCommands.restore(snapshot.emulator, snapshot.id)!!, null)
        }

        override suspend fun emulators(folder: String): Map<String, WatchedEmulator> = mapOf(
            "dolphin" to WatchedEmulator("dolphin", "org.dolphinemu.dolphinemu", "Dolphin"),
            "peanuts" to WatchedEmulator("peanuts", "dev.nxnative.android.peanuts", "Peanuts Native"),
            "ppsspp" to WatchedEmulator("ppsspp", "org.ppsspp.ppsspp", "PPSSPP"),
            "gamehub_lite" to WatchedEmulator("gamehub_lite", "gamehub.lite", "GameHub Lite"),
            "gamenative" to WatchedEmulator("gamenative", "app.gamenative", "GameNative"),
            "winlator" to WatchedEmulator("winlator", "com.winlator", null),
        )

        override fun clearOutcome() {
            cleared++
        }

        override val pcEmulators = setOf("gamehub_lite", "gamenative")
        var containers: List<CopyContainer> = emptyList()
        var plan: CopyPlanState = CopyPlanState.Loading
        var run: CopyRun = CopyRun.Copied(1)
        val plans = mutableListOf<CopyRequest>()
        val copies = mutableListOf<CopyRequest>()

        val containerRequests = mutableListOf<CopyRequest>()

        override suspend fun copyContainers(folder: String, request: CopyRequest): CopyContainers {
            containerRequests += request
            return CopyContainers.Ready(containers)
        }

        override suspend fun planCopy(folder: String, request: CopyRequest): CopyPlanState {
            plans += request
            return plan
        }

        override suspend fun copy(folder: String, request: CopyRequest): CopyRun {
            copies += request
            return run
        }

        override var transferable = true
        var exportResult: ExportResult = ExportResult.Done("/sdcard/Download/SaveScript-export/x.savescript.tar", 1, null)
        var files: List<ImportFile> = emptyList()
        var importPlans: (ImportRequest) -> ImportPlanState = { ImportPlanState.Loading }
        var importRun: ImportRun = ImportRun.Failed(UiText.Raw("not set"))
        val exports = mutableListOf<Snapshot>()
        val planned = mutableListOf<ImportRequest>()
        val imports = mutableListOf<ImportRequest>()

        override suspend fun export(folder: String, snapshot: Snapshot): ExportResult {
            exports += snapshot
            return exportResult
        }

        override suspend fun importFiles(): List<ImportFile> = files

        var copied: ImportFile? = null
        var copyGate: CompletableDeferred<Unit>? = null
        val documentCopies = mutableListOf<String>()

        override suspend fun copyDocument(uri: String): ImportFile? {
            documentCopies += uri
            copyGate?.await()
            return copied
        }

        override suspend fun planImport(folder: String, request: ImportRequest): ImportPlanState {
            planned += request
            return importPlans(request)
        }

        override suspend fun importSnapshot(folder: String, request: ImportRequest): ImportRun {
            imports += request
            return importRun
        }

        override var appsAvailable = false
        override val appRestoreCommandId = SaveScriptCommands.APP_RESTORE.id
        var appsInfo = AppsInfo(keep = 3)
        val appRestores = mutableListOf<Pair<String, AppBackup>>()
        var appRestoreGate: CompletableDeferred<Unit>? = null

        override suspend fun appsInfo(folder: String, packages: Set<String>): AppsInfo =
            appsInfo.copy(installed = appsInfo.installed.filterKeys { it in packages })

        override suspend fun restoreApp(folder: String, backup: AppBackup): CommandOutcome? {
            appRestores += folder to backup
            appRestoreGate?.await()
            return CommandOutcome.Done(folder, SaveScriptCommands.APP_RESTORE, null)
        }
    }
}
