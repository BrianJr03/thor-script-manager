package jr.brian.thorsm.ui.apps

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.Busy
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppBackupRequest
import jr.brian.thorsm.data.apps.AppFlag
import jr.brian.thorsm.data.apps.AppList
import jr.brian.thorsm.data.apps.AppsRead
import jr.brian.thorsm.data.apps.InstalledApp
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunEnd
import jr.brian.thorsm.data.progress.RunProgress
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

/** The app backup picker's flows, as the ViewModel runs them: list, filter, confirm, start, follow, and back. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppBackupsControllerTest {
    private val gameHub = InstalledApp("gamehub.lite", 10_231, 52, "5.1.2", null, 100, 1_000, 50, setOf(AppFlag.SPLIT))
    private val dolphin = InstalledApp("org.dolphinemu.dolphinemu", 10_190, 2609, "2609b", null, 48, 620, 12)
    private val thorsm = InstalledApp("jr.brian.thorsm", flags = setOf(AppFlag.THORSM))
    private val unnamed = InstalledApp("a.unnamed.app")
    private val list = AppList(1, "0.1.8", listOf(gameHub, dolphin, thorsm, unnamed))
    private val oldBackup = AppBackup("gamehub.lite", "2026-12-12_090000", 1_796_900_000, 1_200, "5.1.1")
    private val newBackup = AppBackup("gamehub.lite", "2026-12-13_101500", 1_796_990_000, 1_300, "5.1.2")

    @Test
    fun `the last list is read for the version, by name, with each app's newest backup`() = withController { controller, source, _ ->
        val state = controller.state.value
        assertTrue(state.available)
        assertEquals(true, state.supported)
        assertTrue(state.listed)
        assertFalse(state.open)
        assertTrue(source.refreshes.isEmpty())
        assertEquals(listOf("v0.1.8"), source.resumed)
        // By name in any case; an app without one by its package.
        assertEquals(listOf("a.unnamed.app", "Dolphin", "GameHub Lite", "ThorSM"), state.apps.map { it.label })
        assertEquals(newBackup, state.apps[2].lastBackup)
        assertEquals(1, state.backedUp)
    }

    @Test
    fun `an older version without the app commands needs an update and lists nothing`() = withController(supported = false) { controller, source, _ ->
        assertEquals(false, controller.state.value.supported)
        assertTrue(controller.state.value.apps.isEmpty())
        controller.onIntent(AppBackupsIntent.Open)
        assertTrue(source.refreshes.isEmpty())
        assertTrue(source.resumed.isEmpty())
    }

    @Test
    fun `opening makes the list again, showing the last one meanwhile`() = withController { controller, source, _ ->
        val made = CompletableDeferred<Unit>()
        source.refreshGate = made
        controller.onIntent(AppBackupsIntent.Open)
        assertTrue(controller.state.value.open)
        assertTrue(controller.state.value.loading)
        assertEquals(4, controller.state.value.apps.size)
        // A second press while it's being made does nothing, and nothing starts meanwhile.
        controller.onIntent(AppBackupsIntent.Refresh)
        controller.onIntent(AppBackupsIntent.AskBackup("gamehub.lite"))
        assertNull(controller.state.value.confirm)
        source.list = list.copy(apps = listOf(gameHub, dolphin))
        source.error = UiText.Res(R.string.app_backups_needs_root)
        made.complete(Unit)
        assertEquals(listOf("v0.1.8"), source.refreshes)
        assertFalse(controller.state.value.loading)
        assertEquals(listOf("Dolphin", "GameHub Lite"), controller.state.value.apps.map { it.label })
        assertEquals(UiText.Res(R.string.app_backups_needs_root), controller.state.value.error)
    }

    @Test
    fun `the filters and the search pick the rows shown`() = withController { controller, _, _ ->
        controller.onIntent(AppBackupsIntent.Open)
        val state = controller.state.value
        assertEquals(4, state.count(AppsFilter.ALL))
        assertEquals(1, state.count(AppsFilter.BACKED_UP))
        assertEquals(3, state.count(AppsFilter.NOT_BACKED_UP))
        controller.onIntent(AppBackupsIntent.Filter(AppsFilter.BACKED_UP))
        assertEquals(listOf("gamehub.lite"), controller.state.value.visible.map { it.packageName })
        controller.onIntent(AppBackupsIntent.Filter(AppsFilter.ALL))
        // By name or package, any case, every word.
        controller.onIntent(AppBackupsIntent.Search("DOLPH"))
        assertEquals(listOf("org.dolphinemu.dolphinemu"), controller.state.value.visible.map { it.packageName })
        controller.onIntent(AppBackupsIntent.Search("unnamed app"))
        assertEquals(listOf("a.unnamed.app"), controller.state.value.visible.map { it.packageName })
        controller.onIntent(AppBackupsIntent.Search("zzz"))
        assertTrue(controller.state.value.visible.isEmpty())
    }

    @Test
    fun `an app with game installs asks to skip them, and the confirmed backup starts in the background`() = withController { controller, source, _ ->
        controller.onIntent(AppBackupsIntent.Open)
        controller.onIntent(AppBackupsIntent.AskBackup("gamehub.lite"))
        val confirm = controller.state.value.confirm!!
        assertEquals("gamehub.lite", confirm.row.packageName)
        assertEquals(true, confirm.skipGameFiles)
        assertEquals(source.free, confirm.freeBytes)
        // 100 APK + 1000 data - 50 cache.
        assertEquals(1_050L, confirm.estimate)
        assertFalse(confirm.lowSpace)
        controller.onIntent(AppBackupsIntent.ToggleGameFiles)
        assertEquals(false, controller.state.value.confirm?.skipGameFiles)
        controller.onIntent(AppBackupsIntent.ConfirmBackup)
        assertNull(controller.state.value.confirm)
        assertEquals(listOf(AppBackupRequest("gamehub.lite", keepGameFiles = true)), source.started)
    }

    @Test
    fun `other apps have no game installs to skip, and a low free space is flagged`() = withController { controller, source, _ ->
        source.free = 1_000L
        controller.onIntent(AppBackupsIntent.Open)
        controller.onIntent(AppBackupsIntent.AskBackup("org.dolphinemu.dolphinemu"))
        val confirm = controller.state.value.confirm!!
        assertNull(confirm.skipGameFiles)
        assertTrue(confirm.lowSpace)
        controller.onIntent(AppBackupsIntent.ConfirmBackup)
        assertEquals(listOf(AppBackupRequest("org.dolphinemu.dolphinemu")), source.started)
    }

    @Test
    fun `apps that can't be backed up, a running backup and a busy script ask nothing`() = withController { controller, source, _ ->
        controller.onIntent(AppBackupsIntent.Open)
        controller.onIntent(AppBackupsIntent.AskBackup("jr.brian.thorsm"))
        assertNull(controller.state.value.confirm)
        source.run.value = ProgressRun("v0.1.8", RunCommand.APP_BACKUP, "org.dolphinemu.dolphinemu", 1)
        assertTrue(controller.state.value.running)
        controller.onIntent(AppBackupsIntent.AskBackup("gamehub.lite"))
        assertNull(controller.state.value.confirm)
        source.run.value = null
        source.scripts.update { it.copy(busy = Busy("v0.1.8", SaveScriptCommands.BACKUP_NOW)) }
        controller.onIntent(AppBackupsIntent.AskBackup("gamehub.lite"))
        assertNull(controller.state.value.confirm)
        // Another long run (a restore in the background) blocks it too.
        source.scripts.update { it.copy(busy = null, longRun = true) }
        controller.onIntent(AppBackupsIntent.AskBackup("gamehub.lite"))
        assertNull(controller.state.value.confirm)
    }

    @Test
    fun `a start that fails says why, and Dismiss clears it`() = withController { controller, source, _ ->
        source.startError = UiText.Res(R.string.app_backups_needs_root)
        controller.onIntent(AppBackupsIntent.Open)
        controller.onIntent(AppBackupsIntent.AskBackup("org.dolphinemu.dolphinemu"))
        controller.onIntent(AppBackupsIntent.ConfirmBackup)
        assertEquals(UiText.Res(R.string.app_backups_start_failed, listOf(UiText.Res(R.string.app_backups_needs_root))), controller.state.value.startError)
        controller.onIntent(AppBackupsIntent.DismissResult)
        assertNull(controller.state.value.startError)
    }

    @Test
    fun `a backup refused while a run started elsewhere holds the lock says it didn't start`() = withController { controller, source, _ ->
        controller.onIntent(AppBackupsIntent.Open)
        controller.onIntent(AppBackupsIntent.AskBackup("org.dolphinemu.dolphinemu"))
        controller.onIntent(AppBackupsIntent.ConfirmBackup)
        val mine = ProgressRun("v0.1.8", RunCommand.APP_BACKUP, "org.dolphinemu.dolphinemu", 100)
        source.run.value = mine
        assertNull(controller.state.value.startError)
        // SaveScript refused it, and the watcher's backup that held the lock is followed instead.
        val refused = mine.copy(end = RunEnd.Refused(UiText.Raw("appbackup: another snapshot is in progress")))
        source.run.value = ProgressRun("v0.1.8", RunCommand.NOW, null, 98, resumed = true, insteadOf = refused)
        assertEquals(UiText.Res(R.string.progress_end_refused), controller.state.value.startError)
        assertNull(controller.state.value.run)
        controller.onIntent(AppBackupsIntent.DismissResult)
        assertNull(controller.state.value.startError)
        // The followed run ending doesn't bring it back.
        source.run.value = source.run.value?.copy(end = RunEnd.Done("now: 1 backed up"))
        assertNull(controller.state.value.startError)
    }

    @Test
    fun `a refusal of a backup this picker didn't ask for says nothing`() = withController { controller, source, _ ->
        controller.onIntent(AppBackupsIntent.Open)
        val other = ProgressRun("v0.1.8", RunCommand.APP_BACKUP, "gamehub.lite", 100, end = RunEnd.Refused(UiText.Raw("busy")))
        source.run.value = ProgressRun("v0.1.8", RunCommand.NOW, null, 98, resumed = true, insteadOf = other)
        assertNull(controller.state.value.startError)
    }

    @Test
    fun `a backup that's done reads the backups again`() = withController { controller, source, _ ->
        source.backups = listOf(oldBackup)
        source.scripts.update { it.copy(active = it.active.copy(activeFolder = "v0.1.9")) }
        assertEquals(oldBackup, controller.state.value.apps.first { it.packageName == "gamehub.lite" }.lastBackup)
        val progress = RunProgress(2, "0.1.8", 4242, RunCommand.APP_BACKUP, "gamehub.lite", newBackup.id, "data", 5, 10)
        source.run.value = ProgressRun("v0.1.9", RunCommand.APP_BACKUP, "gamehub.lite", 1).withProgress(progress)
        assertEquals("GameHub Lite", controller.state.value.runRow?.label)
        source.backups = listOf(oldBackup, newBackup)
        source.run.value = source.run.value?.copy(end = RunEnd.Done("appbackup: gamehub.lite backed up (${newBackup.id}, 1300 bytes)"))
        assertEquals(newBackup, controller.state.value.apps.first { it.packageName == "gamehub.lite" }.lastBackup)
        // Another version's run, or another command's, doesn't show.
        source.run.value = ProgressRun("v0.1.7", RunCommand.APP_BACKUP, "gamehub.lite", 1)
        assertNull(controller.state.value.run)
        source.run.value = ProgressRun("v0.1.9", RunCommand.RESTORE, "dolphin", 1)
        assertNull(controller.state.value.run)
    }

    @Test
    fun `the bottom screen follows focus while the pane is on screen`() = withController { controller, source, focus ->
        controller.onIntent(AppBackupsIntent.Open)
        assertNull(focus.panel.value)
        controller.onIntent(AppBackupsIntent.PaneShown(true))
        // Nothing focused yet: the first row, by name.
        assertEquals("a.unnamed.app", focus.panel.value?.row?.packageName)
        assertFalse(focus.panel.value!!.gameFiles)
        controller.onIntent(AppBackupsIntent.Focus("gamehub.lite"))
        assertEquals("gamehub.lite", focus.panel.value?.row?.packageName)
        assertTrue(focus.panel.value!!.gameFiles)
        controller.onIntent(AppBackupsIntent.PaneShown(false))
        assertNull(focus.panel.value)
    }

    @Test
    fun `a search that hides the focused app shows the first app found, and none when nothing is found`() =
        withController { controller, _, focus ->
            controller.onIntent(AppBackupsIntent.Open)
            controller.onIntent(AppBackupsIntent.PaneShown(true))
            controller.onIntent(AppBackupsIntent.Focus("gamehub.lite"))
            controller.onIntent(AppBackupsIntent.Search("dolphin"))
            assertEquals("org.dolphinemu.dolphinemu", controller.state.value.focusedRow?.packageName)
            assertEquals("org.dolphinemu.dolphinemu", focus.panel.value?.row?.packageName)
            controller.onIntent(AppBackupsIntent.Search("zzz"))
            assertNull(focus.panel.value?.row)
            // Clearing the search shows the focused app again.
            controller.onIntent(AppBackupsIntent.Search(""))
            assertEquals("gamehub.lite", focus.panel.value?.row?.packageName)
        }

    @Test
    fun `a filter that hides the focused app shows the first app it lets through`() = withController { controller, _, _ ->
        controller.onIntent(AppBackupsIntent.Open)
        controller.onIntent(AppBackupsIntent.Focus("gamehub.lite"))
        controller.onIntent(AppBackupsIntent.Filter(AppsFilter.NOT_BACKED_UP))
        assertEquals("a.unnamed.app", controller.state.value.focusedRow?.packageName)
        controller.onIntent(AppBackupsIntent.Filter(AppsFilter.BACKED_UP))
        assertEquals("gamehub.lite", controller.state.value.focusedRow?.packageName)
    }

    @Test
    fun `tapping an app to back it up shows that app on the bottom screen`() = withController { controller, _, focus ->
        controller.onIntent(AppBackupsIntent.Open)
        controller.onIntent(AppBackupsIntent.PaneShown(true))
        controller.onIntent(AppBackupsIntent.Focus("gamehub.lite"))
        // A touch tap asks for the backup without moving controller focus.
        controller.onIntent(AppBackupsIntent.AskBackup("org.dolphinemu.dolphinemu"))
        assertEquals("org.dolphinemu.dolphinemu", focus.panel.value?.row?.packageName)
        assertEquals("org.dolphinemu.dolphinemu", controller.state.value.confirm?.row?.packageName)
    }

    @Test
    fun `B closes the confirmation, then the picker`() = withController { controller, _, _ ->
        controller.onIntent(AppBackupsIntent.Open)
        controller.onIntent(AppBackupsIntent.AskBackup("gamehub.lite"))
        controller.onIntent(AppBackupsIntent.Back)
        assertNull(controller.state.value.confirm)
        assertTrue(controller.state.value.open)
        controller.onIntent(AppBackupsIntent.Back)
        assertFalse(controller.state.value.open)
    }

    private fun withController(
        supported: Boolean = true,
        block: suspend TestScope.(AppBackupsController, FakeSource, AppBackupsFocusStore) -> Unit,
    ) = runTest(UnconfinedTestDispatcher()) {
        val source = FakeSource(list, listOf(oldBackup, newBackup), supported)
        val focus = AppBackupsFocusStore()
        val controller = AppBackupsController(source, focus, backgroundScope, SharingStarted.Eagerly)
        block(controller, source, focus)
    }

    /** SaveScript with version v0.1.8 active and root; refreshes wait for their gate when set. */
    private class FakeSource(var list: AppList?, var backups: List<AppBackup>, private val isSupported: Boolean) : AppBackupsSource {
        override val scripts = MutableStateFlow(
            ScriptSnapshot(
                loaded = true,
                rootAvailable = true,
                active = ScriptSnapshot.EMPTY_ACTIVE.copy(activeFolder = "v0.1.8"),
                profile = SaveScriptProfile,
            ),
        )
        override val run = MutableStateFlow<ProgressRun?>(null)
        override val gameFilesApps = setOf("gamehub.lite", "app.gamenative")
        val refreshes = mutableListOf<String>()
        val resumed = mutableListOf<String>()
        val started = mutableListOf<AppBackupRequest>()
        var refreshGate: CompletableDeferred<Unit>? = null
        var error: UiText? = null
        var startError: UiText? = null
        var free: Long? = 10_000_000_000L

        override suspend fun supported(folder: String): Boolean = isSupported

        override suspend fun read(folder: String): AppList? = list

        override suspend fun refresh(folder: String): AppsRead {
            refreshes += folder
            refreshGate?.await()
            return AppsRead(list, error)
        }

        override suspend fun backups(folder: String): List<AppBackup> = backups

        override suspend fun labels(packages: List<String>): Map<String, String> = mapOf(
            "gamehub.lite" to "GameHub Lite",
            "org.dolphinemu.dolphinemu" to "Dolphin",
            "jr.brian.thorsm" to "ThorSM",
        ).filterKeys { it in packages }

        override suspend fun freeBytes(folder: String): Long? = free

        override suspend fun start(folder: String, request: AppBackupRequest): UiText? {
            started += request
            return startError
        }

        override suspend fun resume(folder: String) {
            resumed += folder
        }

        override fun dismiss() {
            run.update { if (it?.running == false) null else it }
        }
    }
}
