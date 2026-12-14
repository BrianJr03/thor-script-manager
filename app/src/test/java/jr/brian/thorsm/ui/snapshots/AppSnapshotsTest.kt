package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.data.Busy
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.InstalledAppInfo
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotsData
import jr.brian.thorsm.ui.snapshots.SnapshotsControllerTest.FakeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** Whole app backups in the snapshot browser: the Apps rows, one app's backups, the bottom screen, and a restore. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppSnapshotsTest {
    private val hubNew = AppBackup("gamehub.lite", "2026-12-13_101500", 1_796_990_000, 1_300, "5.1.2")
    private val hubOld = AppBackup("gamehub.lite", "2026-12-09_222144", 1_796_900_000, 1_200, "5.0.9")
    private val gone = AppBackup("com.example.gone", "2026-11-30_090000", 1_796_000_000, 48, null)
    private val zed = AppBackup("dev.zed", "2026-12-01_090000", 1_796_100_000, 10, "1")
    private val dolphin = Snapshot("dolphin", "2026-12-09_222144", 1_796_872_904, 28_648_292, 186, "2609b", false)
    private val data = SnapshotsData(listed = true, snapshots = listOf(dolphin), appBackups = listOf(hubOld, gone, hubNew, zed))
    private val installed = mapOf(
        "gamehub.lite" to InstalledAppInfo("GameHub Lite", "5.1.2"),
        "dev.zed" to InstalledAppInfo("Alpha", "2"),
        "org.not.backed.up" to InstalledAppInfo("Other", "1"),
    )

    @Test
    fun `apps are A to Z by name, a gone app by its package, each with its backups newest first`() {
        val apps = SnapshotApp.of(data.appBackups, installed)
        assertEquals(listOf("dev.zed", "com.example.gone", "gamehub.lite"), apps.map { it.packageName })
        assertEquals(listOf("Alpha", "com.example.gone", "GameHub Lite"), apps.map { it.name })
        val hub = apps.last()
        assertEquals(listOf(hubNew, hubOld), hub.backups)
        assertEquals(2_500, hub.bytes)
        assertEquals(hubOld, hub.oldest)
        assertTrue(hub.installed)
        assertFalse(hub.versionDiffers(hubNew))
        assertTrue(hub.versionDiffers(hubOld))
        val goneApp = apps[1]
        assertFalse(goneApp.installed)
        assertFalse(goneApp.named)
        assertFalse(goneApp.versionDiffers(gone))
    }

    @Test
    fun `the browser lists the apps with what the version says about them`() = withController { controller, _, _ ->
        val state = controller.state.value
        assertTrue(state.appsAvailable)
        assertTrue(state.appsSupported)
        assertEquals(3, state.appKeep)
        assertEquals(listOf("dev.zed", "com.example.gone", "gamehub.lite"), state.apps.map { it.packageName })
        assertEquals("GameHub Lite", state.apps.last().label)
    }

    @Test
    fun `an app opens its backups, the bottom screen follows, and B goes back to its row`() = withController { controller, _, focus ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.PaneShown(true))
        controller.onIntent(SnapshotsIntent.FocusApp("gamehub.lite"))
        assertEquals("gamehub.lite", focus.panel.value?.app?.packageName)
        assertEquals(SnapshotsStep.EMULATORS, focus.panel.value?.step)
        // An emulator row takes the focus back.
        controller.onIntent(SnapshotsIntent.FocusEmulator("dolphin"))
        assertNull(focus.panel.value?.app)
        assertEquals("dolphin", focus.panel.value?.emulator?.id)
        controller.onIntent(SnapshotsIntent.SelectApp("gamehub.lite"))
        val state = controller.state.value
        assertEquals(SnapshotsStep.APP_BACKUPS, state.step)
        assertEquals(listOf(hubNew, hubOld), state.selectedApp?.backups)
        assertNull(state.selected)
        controller.onIntent(SnapshotsIntent.FocusAppBackup(hubOld.id))
        assertEquals(SnapshotsStep.APP_BACKUPS, focus.panel.value?.step)
        assertEquals(hubOld, focus.panel.value?.appBackup)
        assertEquals(hubOld, controller.state.value.focusedAppBackup)
        controller.onIntent(SnapshotsIntent.Back)
        assertNull(controller.state.value.selectedApp)
        assertEquals(appFocusKey("gamehub.lite"), controller.state.value.focusBack)
        // An app with no backups opens nothing.
        controller.onIntent(SnapshotsIntent.SelectApp("org.not.backed.up"))
        assertNull(controller.state.value.selectedApp)
    }

    @Test
    fun `B closes the restore confirmation before it leaves the app`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectApp("gamehub.lite"))
        controller.onIntent(SnapshotsIntent.AskAppRestore(hubOld.id))
        assertEquals(hubOld, controller.state.value.confirmApp)
        controller.onIntent(SnapshotsIntent.Back)
        assertNull(controller.state.value.confirmApp)
        assertEquals("gamehub.lite", controller.state.value.selectedApp?.packageName)
        controller.onIntent(SnapshotsIntent.AskAppRestore(hubOld.id))
        controller.onIntent(SnapshotsIntent.CancelAppRestore)
        assertNull(controller.state.value.confirmApp)
        assertTrue(source.appRestores.isEmpty())
    }

    @Test
    fun `a confirmed restore runs, waits, then makes the list again quietly`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectApp("gamehub.lite"))
        controller.onIntent(SnapshotsIntent.AskAppRestore(hubOld.id))
        val gate = CompletableDeferred<Unit>()
        source.appRestoreGate = gate
        source.refreshes.clear()
        controller.onIntent(SnapshotsIntent.ConfirmAppRestore)
        assertEquals(listOf("v0.1.4" to hubOld), source.appRestores)
        val running = controller.state.value
        assertNull(running.confirmApp)
        assertEquals(hubOld, running.restoringApp)
        assertFalse(running.canRestore)
        // Nothing else restores meanwhile.
        controller.onIntent(SnapshotsIntent.AskAppRestore(hubNew.id))
        assertNull(controller.state.value.confirmApp)
        // The restore took a backup of the app first: the list has it once it's made again.
        val preBackup = AppBackup("gamehub.lite", "2026-12-14_080000", 1_797_000_000, 1_400, "5.1.2")
        source.data = data.copy(appBackups = data.appBackups + preBackup)
        gate.complete(Unit)
        assertNull(controller.state.value.restoringApp)
        assertEquals(listOf("v0.1.4" to true), source.refreshes)
        assertEquals(preBackup, controller.state.value.selectedApp?.newest)
    }

    @Test
    fun `nothing is restored while a command or a long run goes on`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectApp("gamehub.lite"))
        source.scripts.update { it.copy(longRun = true) }
        controller.onIntent(SnapshotsIntent.AskAppRestore(hubOld.id))
        assertNull(controller.state.value.confirmApp)
        source.scripts.update { it.copy(longRun = false) }
        controller.onIntent(SnapshotsIntent.AskAppRestore(hubOld.id))
        source.scripts.update { it.copy(busy = Busy("v0.1.4", SaveScriptCommands.BACKUP_NOW)) }
        controller.onIntent(SnapshotsIntent.ConfirmAppRestore)
        assertTrue(source.appRestores.isEmpty())
        assertNull(controller.state.value.confirmApp)
    }

    @Test
    fun `an app that's gone from the list closes back to the apps`() = withController { controller, source, _ ->
        controller.onIntent(SnapshotsIntent.Open)
        controller.onIntent(SnapshotsIntent.SelectApp("com.example.gone"))
        source.data = data.copy(appBackups = data.appBackups - gone)
        controller.onIntent(SnapshotsIntent.Refresh)
        assertNull(controller.state.value.selectedApp)
        assertEquals(appFocusKey("com.example.gone"), controller.state.value.focusBack)
    }

    @Test
    fun `a version without app backups says so and lists none`() = withController(supported = false) { controller, _, _ ->
        assertFalse(controller.state.value.appsSupported)
    }

    private fun withController(supported: Boolean = true, block: suspend TestScope.(SnapshotsController, FakeSource, SnapshotsFocusStore) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val source = FakeSource(data).apply {
                appsAvailable = true
                appsInfo = AppsInfo(supported = supported, keep = 3, installed = installed)
            }
            val focus = SnapshotsFocusStore()
            val controller = SnapshotsController(source, focus, backgroundScope, SharingStarted.Eagerly)
            block(controller, source, focus)
        }
}
