package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.snapshots.CopyFile
import jr.brian.thorsm.data.snapshots.CopyFileAction
import jr.brian.thorsm.data.snapshots.CopyPlan
import jr.brian.thorsm.data.snapshots.CopyRefusal
import jr.brian.thorsm.data.snapshots.CopyRequest
import jr.brian.thorsm.data.snapshots.CopyWarning
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotGames
import jr.brian.thorsm.data.snapshots.SnapshotReason
import jr.brian.thorsm.data.snapshots.SnapshotsData
import jr.brian.thorsm.ui.tools.WatchedEmulator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Copy save to…: the steps from X on a PC app's snapshot to the copy, and back. */
@OptIn(ExperimentalCoroutinesApi::class)
class CopySaveTest {
    private val gta4 = "virtual_containers/local_ed49:AppData/Roaming/Goldberg SocialClub Emu Saves/GTA IV"
    private val rockstar = "virtual_containers/local_ed49:AppData/Local/Rockstar Games"
    private val two = Snapshot("gamehub_lite", "s2", 2, 10, 3, null, false, SnapshotReason.CLOSE, SnapshotGames.Chosen(listOf(gta4, rockstar)))
    private val one = Snapshot("gamehub_lite", "s1", 1, 10, 3, null, false, SnapshotReason.CLOSE, SnapshotGames.Chosen(listOf(gta4)))
    private val everything = Snapshot("gamehub_lite", "s0-prerestore", 0, 10, 3, null, false, SnapshotReason.PRERESTORE, SnapshotGames.Everything)
    private val dolphin = Snapshot("dolphin", "d1", 1, 10, 3, null, false, SnapshotReason.CLOSE, SnapshotGames.Chosen(listOf("RMCE")))
    private val data = SnapshotsData(listed = true, snapshots = listOf(two, one, everything, dolphin), gameNames = mapOf("gamehub_lite" to mapOf(gta4 to "GTA IV")))

    private val sameGame = CopyContainer("xuser-CUSTOM_GAME_1926969960", UiText.Raw("Custom game 1926969960"), hasGame = true)
    private val ownContainer = CopyContainer("virtual_containers/local_ed49", UiText.Raw("Local game · GTA IV"), hasGame = true)
    private val plan = CopyPlan(
        "/t",
        listOf(CopyFile("0F74F4C4/SGTA401", CopyFileAction.NEW, 512, 1), CopyFile("0F74F4C4/SGTA402", CopyFileAction.OVERWRITE, 512, 1, targetNewer = true)),
    )

    @Test
    fun `X opens the flow only on a PC app's snapshot with PC games`() = withCopy { c, _ ->
        c.onIntent(SnapshotsIntent.SelectEmulator("dolphin"))
        c.onIntent(SnapshotsIntent.OpenCopy(dolphin.id))
        assertNull(c.state.value.copy)
        c.onIntent(SnapshotsIntent.Back)
        c.onIntent(SnapshotsIntent.SelectEmulator("gamehub_lite"))
        assertTrue(c.state.value.selectedIsPc)
        c.onIntent(SnapshotsIntent.OpenCopy(everything.id))
        assertNull(c.state.value.copy)
        c.onIntent(SnapshotsIntent.OpenCopy(two.id))
        val flow = c.state.value.copy!!
        assertEquals(CopyStep.GAME, flow.step)
        assertEquals(listOf("GTA IV", "Rockstar Games"), flow.games.map { it.name })
        // Installed PC apps only, the snapshot's own app first.
        assertEquals(listOf("gamehub_lite", "gamenative"), c.state.value.copyApps.map { it.id })
    }

    @Test
    fun `one game skips the first step, and B from the app step closes`() = withCopy { c, _ ->
        c.onIntent(SnapshotsIntent.SelectEmulator("gamehub_lite"))
        c.onIntent(SnapshotsIntent.OpenCopy(one.id))
        assertEquals(CopyStep.APP, c.state.value.copy!!.step)
        c.onIntent(SnapshotsIntent.Back)
        assertNull(c.state.value.copy)
        assertEquals("gamehub_lite", c.state.value.selected?.id)
    }

    @Test
    fun `steps go game, app, container, review, with the plan asked for the choice`() = withCopy { c, source ->
        source.containers = listOf(sameGame)
        source.plan = CopyPlanState.Ready(plan)
        c.onIntent(SnapshotsIntent.SelectEmulator("gamehub_lite"))
        c.onIntent(SnapshotsIntent.OpenCopy(two.id))
        c.onIntent(SnapshotsIntent.CopyPickGame(gta4))
        c.onIntent(SnapshotsIntent.CopyPickApp("gamenative"))
        assertEquals(CopyContainers.Ready(listOf(sameGame)), c.state.value.copy!!.containers)
        // The containers come from SaveScript, asked with no target container.
        assertEquals(listOf(CopyRequest("gamehub_lite", "s2", gta4, "gamenative", null)), source.containerRequests)
        c.onIntent(SnapshotsIntent.CopyPickContainer(sameGame.id))
        val flow = c.state.value.copy!!
        assertEquals(CopyStep.REVIEW, flow.step)
        assertEquals(listOf(CopyRequest("gamehub_lite", "s2", gta4, "gamenative", sameGame.id)), source.plans)
        assertTrue(flow.canStart)
        // B steps back one at a time.
        c.onIntent(SnapshotsIntent.Back)
        assertEquals(CopyStep.CONTAINER, c.state.value.copy!!.step)
        c.onIntent(SnapshotsIntent.Back)
        assertEquals(CopyStep.APP, c.state.value.copy!!.step)
        c.onIntent(SnapshotsIntent.Back)
        assertEquals(CopyStep.GAME, c.state.value.copy!!.step)
    }

    @Test
    fun `the game's own container is left out of its own app's`() = withCopy { c, source ->
        source.containers = listOf(ownContainer, sameGame)
        c.onIntent(SnapshotsIntent.SelectEmulator("gamehub_lite"))
        c.onIntent(SnapshotsIntent.OpenCopy(one.id))
        c.onIntent(SnapshotsIntent.CopyPickApp("gamehub_lite"))
        assertEquals(CopyContainers.Ready(listOf(sameGame)), c.state.value.copy!!.containers)
    }

    @Test
    fun `a refusal or a missing profile choice keeps Start off`() = withCopy { c, source ->
        source.containers = listOf(sameGame)
        source.plan = CopyPlanState.Ready(plan.copy(refusal = CopyRefusal(CopyRefusal.STEAM_USERDATA, "Steam userdata can't be moved")))
        reachReview(c)
        assertFalse(c.state.value.copy!!.canStart)
        c.onIntent(SnapshotsIntent.AskCopy)
        assertFalse(c.state.value.copy!!.confirm)

        c.onIntent(SnapshotsIntent.Back)
        source.plan = CopyPlanState.Ready(plan.copy(warnings = listOf(CopyWarning.ProfileMismatch("0F74F4C4", listOf("638303EC", "11111111")))))
        c.onIntent(SnapshotsIntent.CopyPickContainer(sameGame.id))
        assertFalse(c.state.value.copy!!.canStart)
        c.onIntent(SnapshotsIntent.CopyPickProfile("638303EC"))
        assertTrue(c.state.value.copy!!.canStart)
        assertEquals("0F74F4C4" to "638303EC", c.state.value.copy!!.request()!!.profile)
    }

    @Test
    fun `one target profile is picked already`() = withCopy { c, source ->
        source.containers = listOf(sameGame)
        source.plan = CopyPlanState.Ready(plan.copy(warnings = listOf(CopyWarning.ProfileMismatch("0F74F4C4", listOf("638303EC")))))
        reachReview(c)
        assertEquals("638303EC", c.state.value.copy!!.profile)
        assertTrue(c.state.value.copy!!.canStart)
    }

    @Test
    fun `confirming copies, closes the flow, says how it went and lists the snapshots again`() = withCopy { c, source ->
        source.containers = listOf(sameGame)
        source.plan = CopyPlanState.Ready(plan)
        source.run = CopyRun.Copied(2)
        reachReview(c)
        c.onIntent(SnapshotsIntent.AskCopy)
        assertTrue(c.state.value.copy!!.confirm)
        // B closes the question, not the flow.
        c.onIntent(SnapshotsIntent.Back)
        assertFalse(c.state.value.copy!!.confirm)
        c.onIntent(SnapshotsIntent.AskCopy)
        c.onIntent(SnapshotsIntent.ConfirmCopy)
        assertEquals(1, source.copies.size)
        val state = c.state.value
        assertNull(state.copy)
        assertFalse(state.copying)
        assertEquals(CopyResult.Done(2, "GameNative", sameGame.label), state.copyResult)
        assertTrue(source.refreshes.any { (_, quiet) -> quiet })
    }

    @Test
    fun `a failed copy says whether the safety snapshot undoes it`() = withCopy { c, source ->
        source.containers = listOf(sameGame)
        source.plan = CopyPlanState.Ready(plan)
        source.run = CopyRun.Failed(UiText.Raw("disk full"), safetyTaken = true)
        reachReview(c)
        c.onIntent(SnapshotsIntent.AskCopy)
        c.onIntent(SnapshotsIntent.ConfirmCopy)
        assertEquals(CopyResult.Failed(UiText.Raw("disk full"), safetyTaken = true), c.state.value.copyResult)
        c.onIntent(SnapshotsIntent.DismissCopyResult)
        assertNull(c.state.value.copyResult)
    }

    @Test
    fun `a pre-move snapshot is a safety copy, by its header or its id`() {
        assertEquals(SnapshotReason.PREMOVE, SnapshotReason.of("premove"))
        assertTrue(Snapshot("gamenative", "x", 1, 1, 1, null, false, SnapshotReason.PREMOVE).preMove)
        assertTrue(Snapshot("gamenative", "2026-12-10_203825-premove", 1, 1, 1, null, false).preMove)
        assertFalse(Snapshot("gamenative", "2026-12-10_203825", 1, 1, 1, null, false, SnapshotReason.CLOSE).preMove)
    }

    @Test
    fun `a pre-sync snapshot is a safety copy, by its header or its id`() {
        assertEquals(SnapshotReason.PRESYNC, SnapshotReason.of("presync"))
        assertTrue(Snapshot("asterwake", "x", 1, 1, 1, null, false, SnapshotReason.PRESYNC).preSync)
        assertTrue(Snapshot("asterwake", "2026-12-16_185210-presync", 1, 1, 1, null, false).preSync)
        assertFalse(Snapshot("asterwake", "2026-12-16_185210-presync", 1, 1, 1, null, false, SnapshotReason.CLOSE).preSync)
    }

    @Test
    fun `the running note names the app and the game, never the other processes`() {
        // As SaveScript lists them on the Thor with Balatro open in GameNative.
        val thor = "app.gamenative, logcat, libpulseaudio.so, start.exe, wineserver, C:/windows/system32/services.exe, " +
            "C:/windows/system32/winedevice.exe, C:/windows/system32/plugplay.exe, winhandler.exe, explorer.exe, " +
            "steamclient_loader_x64.exe, Balatro.exe"
        assertEquals("Balatro.exe", runningGame(thor))
        assertEquals(UiText.Res(R.string.copy_save_warn_running_game, listOf("GameNative", "Balatro.exe")), runningNote("GameNative", thor))
        // Only Windows' and the launchers' own: no game in parentheses.
        val system = "app.gamenative, wineserver, start.exe, C:\\windows\\system32\\services.exe, explorer.exe, steamclient_loader.exe"
        assertNull(runningGame(system))
        assertEquals(UiText.Res(R.string.copy_save_warn_running, listOf("GameNative")), runningNote("GameNative", system))
        assertEquals("GTAIV.exe", runningGame("gamehub.lite, Z:/games/GTA IV/GTAIV.exe"))
    }

    @Test
    fun `DroidDeck's Linux games are never offered for copying`() {
        val linux = "linux:.local/share/AntivirusSurvivors"
        val windows = "compatdata/4689340:users/steamuser/AppData/Roaming/Balatro"
        val droiddeck = WatchedEmulator("droiddeck", "com.droiddeck", "DroidDeck")
        fun emulator(vararg keys: String) = SnapshotEmulator(
            droiddeck,
            listOf(Snapshot("droiddeck", "s1", 1, 10, 3, null, false, SnapshotReason.CLOSE, SnapshotGames.Chosen(keys.toList()))),
        )
        assertNull(CopyFlow.start(emulator(linux), "s1"))
        val flow = CopyFlow.start(emulator(linux, windows), "s1")!!
        assertEquals(listOf(windows), flow.games.map { it.key })
        assertEquals(windows, flow.game)
    }

    @Test
    fun `DroidDeck's Steam data is never offered for copying`() {
        val steamData = "steam:userdata/352814189/4689340"
        val windows = "compatdata/4689340:users/steamuser/AppData/Roaming/Balatro"
        val droiddeck = WatchedEmulator("droiddeck", "com.droiddeck", "DroidDeck")
        fun emulator(vararg keys: String) = SnapshotEmulator(
            droiddeck,
            listOf(Snapshot("droiddeck", "s1", 1, 10, 3, null, false, SnapshotReason.CLOSE, SnapshotGames.Chosen(keys.toList()))),
        )
        assertNull(CopyFlow.start(emulator(steamData), "s1"))
        val flow = CopyFlow.start(emulator(steamData, windows, "linux:.local/share/AntivirusSurvivors"), "s1")!!
        assertEquals(listOf(windows), flow.games.map { it.key })
        assertEquals(windows, flow.game)
    }

    @Test
    fun `refusals SaveScript gives a code for read in the user's words`() {
        assertEquals(UiText.Res(R.string.copy_save_refuse_linux), refusalNote(CopyRefusal(CopyRefusal.LINUX_GAME, "can't")))
        assertEquals(UiText.Res(R.string.copy_save_refuse_userdata), refusalNote(CopyRefusal(CopyRefusal.STEAM_USERDATA, "can't")))
        assertEquals(UiText.Res(R.string.copy_save_refuse_missing), refusalNote(CopyRefusal(CopyRefusal.NO_CONTAINER, "can't")))
        assertEquals(UiText.Res(R.string.copy_save_refuse_other, listOf("wine_user says no")), refusalNote(CopyRefusal("wine_user", "wine_user says no")))
    }

    private fun reachReview(c: SnapshotsController) {
        c.onIntent(SnapshotsIntent.SelectEmulator("gamehub_lite"))
        c.onIntent(SnapshotsIntent.OpenCopy(one.id))
        c.onIntent(SnapshotsIntent.CopyPickApp("gamenative"))
        c.onIntent(SnapshotsIntent.CopyPickContainer(sameGame.id))
    }

    private fun withCopy(block: suspend TestScope.(SnapshotsController, SnapshotsControllerTest.FakeSource) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val source = SnapshotsControllerTest.FakeSource(data)
            val controller = SnapshotsController(source, SnapshotsFocusStore(), backgroundScope, SharingStarted.Eagerly)
            controller.onIntent(SnapshotsIntent.Open)
            block(controller, source)
        }
}
