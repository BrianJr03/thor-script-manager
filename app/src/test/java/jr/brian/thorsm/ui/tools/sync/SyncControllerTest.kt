package jr.brian.thorsm.ui.tools.sync

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.conf.SyncConf
import jr.brian.thorsm.data.conf.SyncLink
import jr.brian.thorsm.data.games.GameKind
import jr.brian.thorsm.data.games.GameUnit
import jr.brian.thorsm.data.profile.ProfileCapabilities
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.sync.SyncGroupStatus
import jr.brian.thorsm.data.sync.SyncLast
import jr.brian.thorsm.data.sync.SyncMember
import jr.brian.thorsm.data.sync.SyncState
import jr.brian.thorsm.ui.tools.WatchedEmulator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Sync groups card's flows: capability gating, the link editor's steps and what Link, Pause, Unlink and Undo write. */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncControllerTest {
    private val banana = WatchedEmulator("bananative", "dev.bananative.android", "Banana Native")
    private val asterwake = WatchedEmulator("asterwake", "dev.asterwake.android", "Asterwake")
    private val mkw = "0400C3F00006E000"
    private val dk = "0100A3D008C5C000"
    private val zelda = "0100F2C0115B6000"
    private val units = listOf(
        unit("bananative", mkw, mtime = 200, name = "Mario Kart World"),
        unit("bananative", dk, mtime = 100, name = "Donkey Kong Bananza"),
        unit("asterwake", dk, mtime = 300, name = "Donkey Kong Bananza"),
        unit("retroarch", zelda, mtime = 50, name = "Not a Switch game"),
        unit("asterwake", "_shared", mtime = 50, name = null, kind = GameKind.SHARED),
    )
    private val conf = """
        ENABLED=bananative
        GAMES_bananative="$mkw|$dk"
        EMU_bananative="dev.bananative.android|@nxnative_saves|-"
        EMU_asterwake="dev.asterwake.android|@nxnative_saves|-"
        SYNC=1

    """.trimIndent()

    @Test
    fun `sync groups follow the profile's sync spec and commands`() {
        assertTrue(SaveScriptProfile.capabilities.syncGroups)
        assertFalse(SaveScriptProfile.copy(sync = null).capabilities.syncGroups)
        assertFalse(SaveScriptProfile.copy(commands = SaveScriptProfile.commands - SaveScriptCommands.SYNC).capabilities.syncGroups)
        assertFalse(SaveScriptProfile.copy(commands = SaveScriptProfile.commands - SaveScriptCommands.SYNC_STATUS).capabilities.syncGroups)
        assertFalse(SaveScriptProfile.copy(games = null).capabilities.syncGroups)
        assertFalse(SaveScriptProfile.copy(userFiles = SaveScriptProfile.userFiles - "savescript_sync_request.txt").capabilities.syncGroups)
        assertFalse(ProfileCapabilities(false, false, false, false, false, false, false, false, false, false).tools)
        assertTrue(ProfileCapabilities(false, false, false, false, false, false, false, false, false, false, syncGroups = true).tools)
    }

    @Test
    fun `an older SaveScript can't link`() = withController(supported = false) { controller, source ->
        assertEquals(false, controller.state.value.supported)
        assertFalse(controller.state.value.canLink)
        controller.onIntent(SyncIntent.OpenEditor)
        assertNull(controller.state.value.editor)
        assertTrue(source.statusRuns == 0)
    }

    @Test
    fun `an app not installed blocks linking`() = withController(apps = listOf(banana, asterwake.copy(label = null))) { controller, _ ->
        assertEquals(listOf("asterwake"), controller.state.value.missingApps.map { it.id })
        controller.onIntent(SyncIntent.OpenEditor)
        assertNull(controller.state.value.editor)
        assertTrue(syncCandidates(units, listOf(banana, asterwake.copy(label = null)), null).isEmpty())
    }

    @Test
    fun `the editor makes the games list again each time it opens`() = withController { controller, source ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.CloseEditor)
        controller.onIntent(SyncIntent.OpenEditor)
        assertEquals(listOf(true, true), source.gameReads)
    }

    @Test
    fun `with every save linked the editor says so`() = withController { controller, _ ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(mkw))
        controller.onIntent(SyncIntent.Link)
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(dk))
        controller.onIntent(SyncIntent.PickSource("asterwake"))
        controller.onIntent(SyncIntent.Link)
        controller.onIntent(SyncIntent.OpenEditor)
        val editor = requireNotNull(controller.state.value.editor)
        assertTrue(editor.candidates.isEmpty())
        assertTrue(editor.allLinked)
    }

    @Test
    fun `nothing to link at all is not every save linked`() = withController(units = emptyList()) { controller, _ ->
        controller.onIntent(SyncIntent.OpenEditor)
        assertFalse(requireNotNull(controller.state.value.editor).allLinked)
    }

    @Test
    fun `a failed sync shows why and Sync now copies from the last source`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        source.state = SyncState.ERROR
        source.reason = "not enough free space"
        controller.onIntent(SyncIntent.Refresh)
        val row = controller.state.value.groups.single()
        assertEquals(SyncRowStatus.FAILED, row.status)
        assertEquals("not enough free space", row.reason)
        // The fake's last sync went asterwake to bananative.
        assertEquals("asterwake", row.retrySource)

        source.state = SyncState.OK
        controller.onIntent(SyncIntent.PickWinner(row.id, requireNotNull(row.retrySource)))
        assertEquals(listOf(Triple("g1", "asterwake", "v0.1.11")), source.requests)
        assertEquals(SyncFocus.Row("g1"), controller.state.value.focus)
        assertEquals(SyncRowStatus.IN_SYNC, controller.state.value.groups.single().status)
    }

    @Test
    fun `with no last sync, Sync now copies from the newest save`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        source.state = SyncState.ERROR
        source.withLast = false
        controller.onIntent(SyncIntent.Refresh)
        val row = controller.state.value.groups.single()
        assertNull(row.reason)
        assertEquals("bananative", row.retrySource)
    }

    @Test
    fun `focus goes to the row after Link, a conflict or an undo, and to Link a game after Back or Unlink`() = withController { controller, _ ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.Back)
        assertEquals(SyncFocus.Link, controller.state.value.focus)
        controller.onIntent(SyncIntent.FocusDone)
        assertNull(controller.state.value.focus)

        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(dk))
        controller.onIntent(SyncIntent.PickSource("asterwake"))
        controller.onIntent(SyncIntent.Link)
        assertEquals(SyncFocus.Row("g1"), controller.state.value.focus)
        assertEquals("g1", controller.state.value.linked)

        controller.onIntent(SyncIntent.OpenConflict("g1"))
        controller.onIntent(SyncIntent.CloseConflict)
        assertNull(controller.state.value.conflict)
        assertEquals(SyncFocus.Row("g1"), controller.state.value.focus)

        controller.onIntent(SyncIntent.AskUndo("g1"))
        controller.onIntent(SyncIntent.ConfirmUndo)
        assertEquals(SyncFocus.Row("g1"), controller.state.value.focus)
        assertTrue(controller.state.value.groups.single().undone)

        controller.onIntent(SyncIntent.AskUnlink("g1"))
        controller.onIntent(SyncIntent.ConfirmUnlink)
        assertEquals(SyncFocus.Link, controller.state.value.focus)
    }

    @Test
    fun `undo runs SaveScript's per-game undo and stays hidden after a restart`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        controller.onIntent(SyncIntent.Refresh)
        controller.onIntent(SyncIntent.AskUndo("g1"))
        controller.onIntent(SyncIntent.ConfirmUndo)
        assertEquals(listOf("g1"), source.undos)
        assertTrue(controller.state.value.groups.single().undone)
        assertNull(controller.state.value.message)

        // A new controller (ThorSM opened again) reads the undo from SaveScript's log against the same LAST.
        val again = SyncController(source, backgroundScope, SharingStarted.Eagerly)
        assertTrue(again.state.value.groups.single().undone)
    }

    @Test
    fun `a failed undo says why and keeps Undo`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        controller.onIntent(SyncIntent.Refresh)
        source.undoError = UiText.Raw("open")
        controller.onIntent(SyncIntent.AskUndo("g1"))
        controller.onIntent(SyncIntent.ConfirmUndo)
        assertEquals(UiText.Raw("open"), controller.state.value.message)
        val row = controller.state.value.groups.single()
        assertFalse(row.undone)
        assertEquals("2026-12-16_201500-presync", row.undo?.second)
        assertEquals(SyncFocus.Row("g1"), controller.state.value.focus)
    }

    @Test
    fun `a first sync that fails during Link leaves the row on Sync now`() = withController { controller, source ->
        source.requestError = UiText.Raw("busy")
        source.statusFails = true
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(mkw))
        controller.onIntent(SyncIntent.Link)
        val row = controller.state.value.groups.single()
        assertEquals(SyncRowStatus.FAILED, row.status)
        assertEquals("bananative", row.retrySource)
        assertTrue(controller.state.value.message != null)
    }

    @Test
    fun `an undone sync is a choice, held until a save is picked (A10)`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        source.state = SyncState.CONFLICT
        source.reason = "undo"
        controller.onIntent(SyncIntent.Refresh)
        val row = controller.state.value.groups.single()
        assertEquals(SyncRowStatus.NEEDS_LOOK, row.status)
        assertEquals(SyncReason.UNDONE, row.knownReason)
        assertNull(row.reason)
        controller.onIntent(SyncIntent.OpenConflict("g1"))
        assertEquals("g1", controller.state.value.conflict)
    }

    @Test
    fun `excluded files fail in ThorSM's words (A15)`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        source.state = SyncState.ERROR
        source.reason = "excluded files"
        controller.onIntent(SyncIntent.Refresh)
        val row = controller.state.value.groups.single()
        assertEquals(SyncRowStatus.FAILED, row.status)
        assertEquals(SyncReason.EXCLUDED_FILES, row.knownReason)
        assertNull(row.reason)
    }

    @Test
    fun `a group SaveScript never synced shows Sync now`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        source.state = SyncState.ERROR
        source.reason = "never_synced"
        source.withLast = false
        controller.onIntent(SyncIntent.Refresh)
        val row = controller.state.value.groups.single()
        assertEquals(SyncRowStatus.FAILED, row.status)
        // Its own wording, not SaveScript's word.
        assertNull(row.reason)
        // OK with no LAST time is the same: nothing was copied yet.
        source.state = SyncState.OK
        source.reason = null
        controller.onIntent(SyncIntent.Refresh)
        assertEquals(SyncRowStatus.FAILED, controller.state.value.groups.single().status)
    }

    @Test
    fun `an error stays until dismissed or the next action works`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        controller.onIntent(SyncIntent.Refresh)
        source.requestError = UiText.Raw("busy")
        controller.onIntent(SyncIntent.PickWinner("g1", "bananative"))
        assertTrue(controller.state.value.message != null)
        source.requestError = null
        controller.onIntent(SyncIntent.SetPaused("g1", true))
        assertNull(controller.state.value.message)
    }

    @Test
    fun `the editor offers Switch 2 saves in either app, one-sided ones included, by name`() = withController { controller, _ ->
        controller.onIntent(SyncIntent.OpenEditor)
        val editor = requireNotNull(controller.state.value.editor)
        assertFalse(editor.loading)
        assertEquals(listOf("Donkey Kong Bananza", "Mario Kart World"), editor.candidates.map { it.name })
        val mario = editor.candidates[1]
        assertEquals(listOf("bananative"), mario.sides.map { it.emulator.id })
        assertEquals(listOf("asterwake"), mario.withoutSave.map { it.id })
        assertEquals("bananative", mario.onlySide?.emulator?.id)
        assertFalse(mario.needsPick)
        // Both sides: the newer one is known, but it's never picked for the user.
        val bananza = editor.candidates[0]
        assertEquals("asterwake", bananza.newest?.emulator?.id)
        assertTrue(bananza.needsPick)
        assertNull(bananza.onlySide)
        assertEquals(listOf("bananative"), bananza.targets("asterwake").map { it.id })
        assertFalse(editor.canLink)
    }

    @Test
    fun `with saves in both apps no source is preselected and Link waits for a pick (A18)`() = withController { controller, source ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(dk))
        val editor = requireNotNull(controller.state.value.editor)
        assertEquals(SyncStep.REVIEW, editor.step)
        assertNull(editor.source)
        assertFalse(editor.canLink)
        controller.onIntent(SyncIntent.Link)
        assertTrue(source.requests.isEmpty())
        assertTrue(SyncConf.read(source.conf, SaveScriptProfile.sync!!).groups.isEmpty())

        // An app with no save of the game can't be the source.
        controller.onIntent(SyncIntent.PickSource("retroarch"))
        assertNull(controller.state.value.editor?.source)

        // The older save is a fine pick: same size, so no warning and no FORCE.
        controller.onIntent(SyncIntent.PickSource("bananative"))
        assertEquals("bananative", controller.state.value.editor?.source)
        assertFalse(controller.state.value.editor?.looksSmaller == true)
        assertTrue(controller.state.value.editor?.canLink == true)
        controller.onIntent(SyncIntent.Link)
        assertEquals(listOf(Triple("g1", "bananative", "v0.1.11")), source.requests)
        assertEquals(listOf(false), source.forces)
    }

    @Test
    fun `a smaller-looking source warns, and FORCE goes only after Copy it anyway (A18)`() = withController(units = mkwIncident) { controller, source ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(mkw))
        assertNull(controller.state.value.editor?.source)

        // Asterwake's fresh 1.4 MB save over Banana Native's 10 MB one.
        controller.onIntent(SyncIntent.PickSource("asterwake"))
        val warned = requireNotNull(controller.state.value.editor)
        assertTrue(warned.looksSmaller)
        assertFalse(warned.shrinkConfirmed)
        assertFalse(warned.canLink)
        controller.onIntent(SyncIntent.Link)
        assertTrue(source.requests.isEmpty())

        // Picking again drops an earlier confirm; the bigger save needs none.
        controller.onIntent(SyncIntent.ConfirmShrink)
        controller.onIntent(SyncIntent.PickSource("bananative"))
        assertFalse(controller.state.value.editor?.looksSmaller == true)
        assertFalse(controller.state.value.editor?.shrinkConfirmed == true)
        controller.onIntent(SyncIntent.PickSource("asterwake"))
        assertFalse(controller.state.value.editor?.canLink == true)

        controller.onIntent(SyncIntent.ConfirmShrink)
        assertTrue(controller.state.value.editor?.canLink == true)
        controller.onIntent(SyncIntent.Link)
        assertEquals(listOf(Triple("g1", "asterwake", "v0.1.11")), source.requests)
        assertEquals(listOf(true), source.forces)
    }

    @Test
    fun `a save under half the other's size looks smaller, unknown sizes never do`() {
        assertTrue(saveLooksSmaller(1_468_006, 10_485_760))
        assertFalse(saveLooksSmaller(5_242_880, 10_485_760))
        assertFalse(saveLooksSmaller(10_485_760, 1_468_006))
        assertFalse(saveLooksSmaller(null, 10_485_760))
        assertFalse(saveLooksSmaller(1, null))
        assertFalse(saveLooksSmaller(0, 0))
    }

    @Test
    fun `a shrink hold shows Needs a look naming the smaller save (A17)`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$mkw|asterwake=$mkw\"\n"
        source.state = SyncState.CONFLICT
        source.reason = "shrink"
        source.members = incidentMembers
        controller.onIntent(SyncIntent.Refresh)
        val row = controller.state.value.groups.single()
        assertEquals(SyncRowStatus.NEEDS_LOOK, row.status)
        assertEquals(SyncReason.SHRINK, row.knownReason)
        assertNull(row.reason)
        assertEquals("asterwake", row.smallerApp)
    }

    @Test
    fun `resolving a shrink with the smaller save warns first and sends FORCE only after the confirm`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$mkw|asterwake=$mkw\"\n"
        source.state = SyncState.CONFLICT
        source.reason = "shrink"
        source.members = incidentMembers
        controller.onIntent(SyncIntent.Refresh)
        controller.onIntent(SyncIntent.OpenConflict("g1"))

        controller.onIntent(SyncIntent.PickWinner("g1", "asterwake"))
        assertEquals("asterwake", controller.state.value.shrinkPick)
        assertTrue(source.requests.isEmpty())

        // B closes just the warning, the pane stays.
        controller.onIntent(SyncIntent.Back)
        assertNull(controller.state.value.shrinkPick)
        assertEquals("g1", controller.state.value.conflict)

        controller.onIntent(SyncIntent.PickWinner("g1", "asterwake"))
        source.state = SyncState.OK
        source.reason = null
        controller.onIntent(SyncIntent.ConfirmShrink)
        assertEquals(listOf(Triple("g1", "asterwake", "v0.1.11")), source.requests)
        assertEquals(listOf(true), source.forces)
        assertNull(controller.state.value.shrinkPick)
        assertNull(controller.state.value.conflict)
    }

    @Test
    fun `keeping the bigger save in a shrink hold needs no warning or FORCE`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$mkw|asterwake=$mkw\"\n"
        source.state = SyncState.CONFLICT
        source.reason = "shrink"
        source.members = incidentMembers
        controller.onIntent(SyncIntent.Refresh)
        controller.onIntent(SyncIntent.OpenConflict("g1"))
        controller.onIntent(SyncIntent.PickWinner("g1", "bananative"))
        assertNull(controller.state.value.shrinkPick)
        assertEquals(listOf(Triple("g1", "bananative", "v0.1.11")), source.requests)
        assertEquals(listOf(false), source.forces)
    }

    @Test
    fun `back goes one step, then out`() = withController { controller, _ ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(mkw))
        assertEquals(SyncStep.REVIEW, controller.state.value.editor?.step)
        assertTrue(controller.state.value.editor?.canLink == true)
        controller.onIntent(SyncIntent.Back)
        assertEquals(SyncStep.GAME, controller.state.value.editor?.step)
        controller.onIntent(SyncIntent.Back)
        assertNull(controller.state.value.editor)
    }

    @Test
    fun `a game not offered can't be picked`() = withController { controller, _ ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(zelda))
        assertEquals(SyncStep.GAME, controller.state.value.editor?.step)
    }

    @Test
    fun `link writes the group and runs the first sync from the only save`() = withController { controller, source ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(mkw))
        controller.onIntent(SyncIntent.Link)

        assertNull(controller.state.value.editor)
        val lines = SyncConf.read(source.conf, SaveScriptProfile.sync!!)
        assertEquals(listOf(SyncLink("bananative", mkw), SyncLink("asterwake", mkw)), lines.group("g1")?.members)
        assertEquals("bananative,asterwake", ConfEditor.value(source.conf, "ENABLED"))
        assertEquals(listOf(Triple("g1", "bananative", "v0.1.11")), source.requests)
        val row = controller.state.value.groups.single()
        assertEquals("Mario Kart World", row.name)
        assertEquals(SyncRowStatus.IN_SYNC, row.status)
        // A linked game isn't offered again.
        controller.onIntent(SyncIntent.OpenEditor)
        assertEquals(listOf(dk), controller.state.value.editor?.candidates?.map { it.key })
    }

    @Test
    fun `pause, unlink and undo write what they say and never more`() = withController { controller, source ->
        controller.onIntent(SyncIntent.OpenEditor)
        controller.onIntent(SyncIntent.PickGame(dk))
        controller.onIntent(SyncIntent.PickSource("asterwake"))
        controller.onIntent(SyncIntent.Link)
        assertEquals(listOf(Triple("g1", "asterwake", "v0.1.11")), source.requests)

        controller.onIntent(SyncIntent.SetPaused("g1", true))
        assertEquals(SyncRowStatus.PAUSED, controller.state.value.groups.single().status)

        controller.onIntent(SyncIntent.AskUndo("g1"))
        controller.onIntent(SyncIntent.ConfirmUndo)
        assertEquals(listOf("g1"), source.undos)

        controller.onIntent(SyncIntent.AskUnlink("g1"))
        assertEquals("g1", controller.state.value.confirmUnlink)
        controller.onIntent(SyncIntent.Back)
        assertNull(controller.state.value.confirmUnlink)
        controller.onIntent(SyncIntent.AskUnlink("g1"))
        controller.onIntent(SyncIntent.ConfirmUnlink)
        assertTrue(controller.state.value.groups.isEmpty())
        // The games line it added stays, so the save keeps being backed up.
        assertTrue(source.conf.contains("GAMES_asterwake=\"$dk\""))
    }

    @Test
    fun `a conflict shows Needs a look and picking a winner runs the request`() = withController { controller, source ->
        source.conf += "SYNC_g1=\"bananative=$dk|asterwake=$dk\"\n"
        source.state = SyncState.CONFLICT
        controller.onIntent(SyncIntent.Refresh)
        assertEquals(SyncRowStatus.NEEDS_LOOK, controller.state.value.groups.single().status)
        controller.onIntent(SyncIntent.OpenConflict("g1"))
        assertEquals("g1", controller.state.value.conflict)
        source.state = SyncState.OK
        controller.onIntent(SyncIntent.PickWinner("g1", "bananative"))
        assertEquals(listOf(Triple("g1", "bananative", "v0.1.11")), source.requests)
        assertNull(controller.state.value.conflict)
        assertEquals(SyncRowStatus.IN_SYNC, controller.state.value.groups.single().status)
    }

    private fun unit(emu: String, key: String, mtime: Long, name: String?, kind: GameKind = GameKind.SAVE, bytes: Long = 1_024) =
        GameUnit(emu, key, kind, bytes = bytes, mtime = mtime, path = "/sdcard/$emu/$key", name = name)

    /** The 2026-12-17 incident: Banana Native's full 10 MB save, and Asterwake's newer, fresh 1.4 MB one. */
    private val mkwIncident = listOf(
        unit("bananative", mkw, mtime = 100, name = "Mario Kart World", bytes = 10_485_760),
        unit("asterwake", mkw, mtime = 300, name = "Mario Kart World", bytes = 1_468_006),
    )
    private val incidentMembers = listOf(
        SyncMember("bananative", mkw, installed = true, liveMtime = 100, liveBytes = 10_485_760, changedSinceSync = false),
        SyncMember("asterwake", mkw, installed = true, liveMtime = 300, liveBytes = 1_468_006, changedSinceSync = true),
    )

    private fun withController(
        supported: Boolean = true,
        apps: List<WatchedEmulator> = listOf(banana, asterwake),
        units: List<GameUnit> = this.units,
        block: suspend TestScope.(SyncController, FakeSource) -> Unit,
    ) = runTest(UnconfinedTestDispatcher()) {
        val source = FakeSource(conf, units, apps, supported)
        block(SyncController(source, backgroundScope, SharingStarted.Eagerly), source)
    }

    /** SaveScript v0.1.11 active, its settings in memory; every request ends in sync and leaves an undo. */
    private class FakeSource(
        var conf: String,
        private val units: List<GameUnit>,
        private val installed: List<WatchedEmulator>,
        private val isSupported: Boolean,
    ) : SyncSource {
        override val scripts = MutableStateFlow(
            ScriptSnapshot(
                loaded = true,
                rootAvailable = true,
                active = ScriptSnapshot.EMPTY_ACTIVE.copy(activeFolder = "v0.1.11", running = true),
                profile = SaveScriptProfile,
            ),
        )
        override val spec = SaveScriptProfile.sync!!
        var state = SyncState.OK
        var statusRuns = 0
        var reason: String? = null
        var withLast = true
        var requestError: UiText? = null
        val gameReads = mutableListOf<Boolean>()
        val requests = mutableListOf<Triple<String, String, String>>()

        /** Each request's FORCE, in the order of [requests]. */
        val forces = mutableListOf<Boolean>()

        /** What `sync status` reports for each group's apps; null for two same-size saves. */
        var members: List<SyncMember>? = null
        val undos = mutableListOf<String>()
        var undoError: UiText? = null
        var statusFails = false
        var log = ""

        override suspend fun supported(folder: String) = isSupported
        override suspend fun settings(folder: String) = conf
        override suspend fun apps(folder: String) = installed
        override suspend fun games(folder: String, refresh: Boolean): SyncGames {
            gameReads += refresh
            return SyncGames(units, null)
        }

        override suspend fun write(folder: String, edit: (String) -> String): UiText? {
            conf = edit(conf)
            return null
        }

        override suspend fun status(folder: String): Map<String, SyncGroupStatus>? {
            statusRuns++
            if (statusFails) return null
            return SyncConf.read(conf, spec).groups.associate { g ->
                val members = members ?: listOf(
                    SyncMember(g.members[0].emulator, g.key, installed = true, liveMtime = 500, liveBytes = 10, changedSinceSync = false),
                    SyncMember(g.members[1].emulator, g.key, installed = true, liveMtime = 400, liveBytes = 10, changedSinceSync = false),
                )
                val last = SyncLast(1L, g.members[1].emulator, g.members[0].emulator, PRESYNC).takeIf { withLast }
                g.id to SyncGroupStatus(g.id, state, reason, members, last)
            }
        }

        override suspend fun request(folder: String, id: String, source: String, force: Boolean): UiText? {
            requests += Triple(id, source, folder)
            forces += force
            return requestError
        }

        override suspend fun undo(folder: String, id: String): UiText? {
            undos += id
            if (undoError == null) log += "2026-12-16 21:00:00 sync $id key undo bananative pre=$PRESYNC files=3\n"
            return undoError
        }

        override suspend fun undone(folder: String): Set<String> = undoneSnapshots(log)

        companion object {
            const val PRESYNC = "2026-12-16_201500-presync"
        }
    }
}
