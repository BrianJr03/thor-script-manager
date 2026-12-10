package jr.brian.thorsm.ui.onboarding

import jr.brian.thorsm.data.settings.OnboardingStore
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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

/** The tour's intents, its auto start and the seen flag it saves. */
@OptIn(ExperimentalCoroutinesApi::class)
class TourViewModelTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val open = TourGate(storageReady = true)

    @Before
    fun setUp() {
        // A plain unconfined Main: the store's writes resume on its own threads, which a test scheduler would park.
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun withVm(autoStart: Boolean = false, seen: Boolean = false, block: suspend (TourViewModel, OnboardingStore) -> Unit) {
        TestDataStores.use(tmp.newFolder().resolve("onboarding.preferences_pb")) { data, _ ->
            val store = OnboardingStore(data)
            if (seen) store.setTourSeen()
            val vm = TourViewModel(store, autoStart)
            withTimeout(TIMEOUT_MS) { vm.state.first { it.seen != null } }
            block(vm, store)
        }
    }

    @Test
    fun `start, next and back move through the steps`() = withVm { vm, _ ->
        vm.onIntent(TourIntent.Start)
        assertEquals(0, vm.state.value.stepIndex)
        vm.onIntent(TourIntent.Next)
        assertEquals(1, vm.state.value.stepIndex)
        vm.onIntent(TourIntent.Back)
        assertEquals(0, vm.state.value.stepIndex)
    }

    @Test
    fun `next on the last step finishes and marks it seen`() = withVm { vm, store ->
        vm.onIntent(TourIntent.Start)
        repeat(TOUR_STEPS.size) { vm.onIntent(TourIntent.Next) }
        assertNull(vm.state.value.stepIndex)
        assertTrue(withTimeout(TIMEOUT_MS) { store.tourSeen.first { it } })
    }

    @Test
    fun `skip ends it and marks it seen`() = withVm { vm, store ->
        vm.onIntent(TourIntent.Start)
        vm.onIntent(TourIntent.Skip)
        assertFalse(vm.state.value.running)
        assertTrue(withTimeout(TIMEOUT_MS) { store.tourSeen.first { it } })
    }

    @Test
    fun `back on the first step leaves the tour`() = withVm { vm, store ->
        vm.onIntent(TourIntent.Start)
        vm.onIntent(TourIntent.Back)
        assertFalse(vm.state.value.running)
        assertTrue(withTimeout(TIMEOUT_MS) { store.tourSeen.first { it } })
    }

    @Test
    fun `start while running keeps the step`() = withVm { vm, _ ->
        vm.onIntent(TourIntent.Start)
        vm.onIntent(TourIntent.Next)
        vm.onIntent(TourIntent.Start)
        assertEquals(1, vm.state.value.stepIndex)
    }

    @Test
    fun `replay works after the tour was seen`() = withVm(seen = true) { vm, _ ->
        vm.onIntent(TourIntent.GateChanged(open))
        assertFalse(vm.state.value.running)
        vm.onIntent(TourIntent.Start)
        assertEquals(0, vm.state.value.stepIndex)
    }

    @Test
    fun `with auto start off a first launch doesn't start it`() = withVm(autoStart = false) { vm, _ ->
        vm.onIntent(TourIntent.GateChanged(open))
        assertFalse(vm.state.value.running)
    }

    @Test
    fun `with auto start on it starts once the storage gate is passed`() = withVm(autoStart = true) { vm, _ ->
        assertFalse(vm.state.value.running)
        vm.onIntent(TourIntent.GateChanged(open))
        assertEquals(0, vm.state.value.stepIndex)
        assertTrue(vm.state.value.visible)
    }

    @Test
    fun `auto start doesn't start a seen tour`() = withVm(autoStart = true, seen = true) { vm, _ ->
        vm.onIntent(TourIntent.GateChanged(open))
        assertFalse(vm.state.value.running)
    }

    @Test
    fun `a skipped auto tour doesn't start again in the same run`() = withVm(autoStart = true) { vm, _ ->
        vm.onIntent(TourIntent.GateChanged(open))
        vm.onIntent(TourIntent.Skip)
        vm.onIntent(TourIntent.GateChanged(open.copy(updateDialogUp = true)))
        vm.onIntent(TourIntent.GateChanged(open))
        assertFalse(vm.state.value.running)
    }

    @Test
    fun `a dialog pauses the tour on its step and it comes back`() = withVm { vm, _ ->
        vm.onIntent(TourIntent.GateChanged(open))
        vm.onIntent(TourIntent.Start)
        vm.onIntent(TourIntent.Next)
        vm.onIntent(TourIntent.GateChanged(open.copy(trustPromptUp = true)))
        assertTrue(vm.state.value.running)
        assertFalse(vm.state.value.visible)
        vm.onIntent(TourIntent.GateChanged(open))
        assertTrue(vm.state.value.visible)
        assertEquals(1, vm.state.value.stepIndex)
    }

    @Test
    fun `next and skip do nothing when the tour isn't running`() = withVm { vm, store ->
        vm.onIntent(TourIntent.Next)
        vm.onIntent(TourIntent.Skip)
        assertNull(vm.state.value.stepIndex)
        assertFalse(store.tourSeen.first())
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
