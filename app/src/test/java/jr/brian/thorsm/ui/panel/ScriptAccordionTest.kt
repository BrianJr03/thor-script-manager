package jr.brian.thorsm.ui.panel

import jr.brian.thorsm.data.code.CodeFocusStore
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.settings.TestDataStores
import jr.brian.thorsm.data.status.ScriptStatus
import jr.brian.thorsm.data.status.ScriptStatusSource
import jr.brian.thorsm.ui.tools.GamesWarningSource
import jr.brian.thorsm.ui.top.ScriptSwitcherIntent
import jr.brian.thorsm.ui.top.ScriptSwitcherUiState
import jr.brian.thorsm.ui.top.ScriptSwitcherViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The bottom screen's list of scripts: open and closed, the "+N running" count, picking, and a single script. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScriptAccordionTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val ayn = AynRamScriptProfile
    private val save = SaveScriptProfile
    private val both = listOf(ayn, save)

    private class FakeStatuses(initial: Map<String, ScriptStatus>) : ScriptStatusSource {
        val known = MutableStateFlow(initial)
        var checks = 0
        override val statuses: Flow<Map<String, ScriptStatus>> = known
        override fun checkNow() {
            checks++
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `closed until opened, with a row per script`() {
        val closed = ScriptSwitcherUiState.of(both, ayn.id, emptyMap(), open = false)
        assertFalse(closed.open)
        assertTrue(closed.visible)
        val open = ScriptSwitcherUiState.of(both, ayn.id, emptyMap(), open = true)
        assertTrue(open.open)
        assertEquals(listOf(ayn.id, save.id), open.options.map { it.id })
    }

    @Test
    fun `+N running counts only the other scripts known to run`() {
        val statuses = mapOf(ayn.id to ScriptStatus(true, "8.6-auto"), save.id to ScriptStatus(true, "v0.1.0"))
        assertEquals(1, ScriptSwitcherUiState.of(both, ayn.id, statuses, open = false).othersRunning)
        // The shown script running doesn't count.
        val onlyShown = statuses + (save.id to ScriptStatus(false, "v0.1.0"))
        assertEquals(0, ScriptSwitcherUiState.of(both, ayn.id, onlyShown, open = false).othersRunning)
        // Unknown doesn't count either.
        val unknown = statuses + (save.id to ScriptStatus(null, "v0.1.0"))
        assertEquals(0, ScriptSwitcherUiState.of(both, ayn.id, unknown, open = false).othersRunning)
        assertNull(ScriptSwitcherUiState.of(both, ayn.id, unknown, open = false).options[1].running)
    }

    @Test
    fun `rows carry each script's version`() {
        val statuses = mapOf(ayn.id to ScriptStatus(true, "8.6-auto"), save.id to ScriptStatus(false, "v0.1.0"))
        val state = ScriptSwitcherUiState.of(both, save.id, statuses, open = true)
        assertEquals(listOf("8.6-auto", "v0.1.0"), state.options.map { it.version })
        assertEquals(save.id, state.active?.id)
        assertEquals(1, state.othersRunning)
    }

    @Test
    fun `a single script shows its header but never opens`() {
        val state = ScriptSwitcherUiState.of(listOf(ayn), ayn.id, mapOf(ayn.id to ScriptStatus(true, "8.6-auto")), open = true)
        assertFalse(state.visible)
        assertFalse(state.open)
        assertEquals(ayn.name, state.active?.name)
        assertEquals(0, state.othersRunning)
    }

    @Test
    fun `A toggles the list, and opening it checks the other scripts`() = withSwitcher(both) { vm, _, statuses ->
        vm.onIntent(ScriptSwitcherIntent.Toggle)
        assertTrue(vm.state.first { it.open }.open)
        assertEquals(1, statuses.checks)
        vm.onIntent(ScriptSwitcherIntent.Toggle)
        assertFalse(vm.state.first { !it.open }.open)
        vm.onIntent(ScriptSwitcherIntent.Open)
        vm.onIntent(ScriptSwitcherIntent.Close)
        assertFalse(vm.state.first { !it.open }.open)
    }

    @Test
    fun `picking a row shows that script everywhere and closes the list`() = withSwitcher(both) { vm, store, _ ->
        vm.onIntent(ScriptSwitcherIntent.Open)
        vm.state.first { it.open }
        vm.onIntent(ScriptSwitcherIntent.Select(save.id))
        withTimeout(TIMEOUT_MS) { store.active.first { it.id == save.id } }
        val after = withTimeout(TIMEOUT_MS) { vm.state.first { it.activeId == save.id } }
        assertFalse(after.open)
        assertEquals(save.id, store.activeId)
    }

    @Test
    fun `picking the shown script just closes the list`() = withSwitcher(both) { vm, store, _ ->
        vm.onIntent(ScriptSwitcherIntent.Open)
        vm.onIntent(ScriptSwitcherIntent.Select(ayn.id))
        assertFalse(vm.state.first { !it.open }.open)
        assertEquals(ayn.id, store.activeId)
    }

    @Test
    fun `R2 and L2 step through the scripts in registry order, wrapping around`() {
        val three = listOf(ayn, save, TestProfiles.OTHER)
        withSwitcher(three) { vm, store, _ ->
            vm.onIntent(ScriptSwitcherIntent.Next)
            store.active.first { it.id == save.id }
            vm.onIntent(ScriptSwitcherIntent.Next)
            store.active.first { it.id == TestProfiles.OTHER.id }
            // Past the last one: back to the first.
            vm.onIntent(ScriptSwitcherIntent.Next)
            store.active.first { it.id == ayn.id }
            // Before the first one: the last.
            vm.onIntent(ScriptSwitcherIntent.Previous)
            store.active.first { it.id == TestProfiles.OTHER.id }
            vm.onIntent(ScriptSwitcherIntent.Previous)
            store.active.first { it.id == save.id }
            // Only which script shows: nothing is started or stopped, and the list stays closed.
            assertFalse(vm.state.first { it.activeId == save.id }.open)
        }
    }

    @Test
    fun `L2 and R2 do nothing with one script`() = withSwitcher(listOf(ayn)) { vm, store, _ ->
        vm.onIntent(ScriptSwitcherIntent.Next)
        vm.onIntent(ScriptSwitcherIntent.Previous)
        assertEquals(ayn.id, store.activeId)
        assertEquals(ayn.id, vm.state.first().activeId)
    }

    @Test
    fun `L2 and R2 do nothing while the list is open`() = withSwitcher(both) { vm, store, _ ->
        vm.onIntent(ScriptSwitcherIntent.Open)
        vm.state.first { it.open }
        vm.onIntent(ScriptSwitcherIntent.Next)
        assertTrue(vm.state.first().open)
        assertEquals(ayn.id, store.activeId)
    }

    @Test
    fun `with one script the list never opens`() = withSwitcher(listOf(ayn)) { vm, _, statuses ->
        vm.onIntent(ScriptSwitcherIntent.Toggle)
        val state = vm.state.first()
        assertFalse(state.open)
        assertFalse(state.visible)
        assertEquals(0, statuses.checks)
    }

    @Test
    fun `coming back checks the other scripts`() = withSwitcher(both) { vm, _, statuses ->
        vm.onIntent(ScriptSwitcherIntent.CheckNow)
        assertEquals(1, statuses.checks)
    }

    @Test
    fun `a script whose games need choosing is marked in the list, selected or not`() {
        val warnings = MutableStateFlow(setOf(save.id))
        withSwitcher(both, warnings) { vm, _, _ ->
            val marked = vm.state.first { state -> state.options.any { it.gamesToChoose } }
            assertEquals(listOf(false, true), marked.options.map { it.gamesToChoose })
            warnings.value = emptySet()
            assertTrue(vm.state.first { state -> state.options.none { it.gamesToChoose } }.options.none { it.gamesToChoose })
        }
    }

    private fun withSwitcher(
        profiles: List<ScriptProfile>,
        warnings: MutableStateFlow<Set<String>> = MutableStateFlow(emptySet()),
        block: suspend (ScriptSwitcherViewModel, ActiveProfileStore, FakeStatuses) -> Unit,
    ) {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            val registry = ProfileRegistry(profiles)
            val activeStore = ActiveProfileStore(store, registry, scope)
            // Start on the first script, whatever the registry's default is, so stepping reads in registry order.
            activeStore.select(profiles.first().id)
            withTimeout(TIMEOUT_MS) { activeStore.active.first { it.id == profiles.first().id } }
            val statuses = FakeStatuses(profiles.associate { it.id to ScriptStatus(running = true, version = null) })
            val games = object : GamesWarningSource {
                override val profiles: StateFlow<Set<String>> = warnings
            }
            val vm = ScriptSwitcherViewModel(registry, activeStore, statuses, CodeFocusStore(), games)
            withTimeout(TIMEOUT_MS) { block(vm, activeStore, statuses) }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
