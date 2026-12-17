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
    fun `the editor offers Switch 2 saves in either app, one-sided ones included, by name`() = withController { controller, _ ->
        controller.onIntent(SyncIntent.OpenEditor)
        val editor = requireNotNull(controller.state.value.editor)
        assertFalse(editor.loading)
        assertEquals(listOf("Donkey Kong Bananza", "Mario Kart World"), editor.candidates.map { it.name })
        val mario = editor.candidates[1]
        assertEquals(listOf("bananative"), mario.sides.map { it.emulator.id })
        assertEquals(listOf("asterwake"), mario.withoutSave.map { it.id })
        assertEquals("bananative", mario.source.emulator.id)
        // Both sides: the newer save wins.
        assertEquals("asterwake", editor.candidates[0].newest?.emulator?.id)
        assertEquals(listOf("bananative"), editor.candidates[0].targets.map { it.id })
        assertFalse(editor.canLink)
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
        controller.onIntent(SyncIntent.Link)
        assertEquals(listOf(Triple("g1", "asterwake", "v0.1.11")), source.requests)

        controller.onIntent(SyncIntent.SetPaused("g1", true))
        assertEquals(SyncRowStatus.PAUSED, controller.state.value.groups.single().status)

        controller.onIntent(SyncIntent.AskUndo("g1"))
        controller.onIntent(SyncIntent.ConfirmUndo)
        assertEquals(listOf("bananative" to "2026-12-16_201500-presync"), source.undos)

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

    private fun unit(emu: String, key: String, mtime: Long, name: String?, kind: GameKind = GameKind.SAVE) =
        GameUnit(emu, key, kind, bytes = 1_024, mtime = mtime, path = "/sdcard/$emu/$key", name = name)

    private fun withController(
        supported: Boolean = true,
        apps: List<WatchedEmulator> = listOf(banana, asterwake),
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
        val requests = mutableListOf<Triple<String, String, String>>()
        val undos = mutableListOf<Pair<String, String>>()

        override suspend fun supported(folder: String) = isSupported
        override suspend fun settings(folder: String) = conf
        override suspend fun apps(folder: String) = installed
        override suspend fun games(folder: String, refresh: Boolean) = SyncGames(units, null)

        override suspend fun write(folder: String, edit: (String) -> String): UiText? {
            conf = edit(conf)
            return null
        }

        override suspend fun status(folder: String): Map<String, SyncGroupStatus> {
            statusRuns++
            return SyncConf.read(conf, spec).groups.associate { g ->
                g.id to SyncGroupStatus(g.id, state, null, emptyList(), SyncLast(1L, g.members[1].emulator, g.members[0].emulator, PRESYNC))
            }
        }

        override suspend fun request(folder: String, id: String, source: String): UiText? {
            requests += Triple(id, source, folder)
            return null
        }

        override suspend fun undo(folder: String, emulator: String, snapshot: String): UiText? {
            undos += emulator to snapshot
            return null
        }

        companion object {
            const val PRESYNC = "2026-12-16_201500-presync"
        }
    }
}
