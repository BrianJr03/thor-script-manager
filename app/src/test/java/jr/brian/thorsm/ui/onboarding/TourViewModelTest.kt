package jr.brian.thorsm.ui.onboarding

import jr.brian.thorsm.data.settings.InMemoryPreferences
import jr.brian.thorsm.data.settings.OnboardingStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The tour's intents, its auto start and the seen flag it saves. The store sits on an in-memory DataStore and Main is
 * a test dispatcher, so every read and write runs on the test scheduler with no wall-clock waits
 * (OnboardingStoreTest covers the real file).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TourViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val open = TourGate(storageReady = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun withVm(
        autoStart: Boolean = false,
        seen: Boolean = false,
        block: suspend TestScope.(TourViewModel, OnboardingStore) -> Unit,
    ) = runTest(dispatcher) {
        val store = OnboardingStore(InMemoryPreferences())
        if (seen) store.setTourSeen()
        val vm = TourViewModel(store, autoStart)
        advanceUntilIdle()
        assertNotNull(vm.state.value.seen)
        block(vm, store)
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
        advanceUntilIdle()
        assertTrue(store.tourSeen.first())
    }

    @Test
    fun `a script without device reports gets no device report step, and Next counts the steps shown`() = withVm { vm, _ ->
        vm.onIntent(TourIntent.ScriptChanged(deviceReport = false))
        vm.onIntent(TourIntent.Start)
        val steps = vm.state.value.steps
        assertEquals(tourSteps(deviceReport = false), steps)
        assertTrue(steps.none { it.spot == TourSpot.REPORT })
        repeat(steps.size - 1) { vm.onIntent(TourIntent.Next) }
        assertEquals(TourSpot.REPLAY_TOUR, vm.state.value.currentStep?.spot)
        vm.onIntent(TourIntent.Next)
        assertFalse(vm.state.value.running)
    }

    @Test
    fun `a script with device reports gets the device report step after Tools`() = withVm { vm, _ ->
        vm.onIntent(TourIntent.ScriptChanged(deviceReport = true))
        assertEquals(tourSteps(deviceReport = true), vm.state.value.steps)
        vm.onIntent(TourIntent.Start)
        val steps = vm.state.value.steps
        assertEquals(tourSteps(deviceReport = false).size + 1, steps.size)
        val tools = steps.indexOfFirst { it.spot == TourSpot.TOOLS }
        repeat(tools + 1) { vm.onIntent(TourIntent.Next) }
        assertEquals(TourSpot.REPORT, vm.state.value.currentStep?.spot)
        repeat(steps.size - tools - 2) { vm.onIntent(TourIntent.Next) }
        assertEquals(TourSpot.REPLAY_TOUR, vm.state.value.currentStep?.spot)
    }

    @Test
    fun `a script change keeps a running tour's steps until the next start`() = withVm { vm, _ ->
        vm.onIntent(TourIntent.ScriptChanged(deviceReport = true))
        vm.onIntent(TourIntent.Start)
        vm.onIntent(TourIntent.ScriptChanged(deviceReport = false))
        assertEquals(tourSteps(deviceReport = true), vm.state.value.steps)
        vm.onIntent(TourIntent.Skip)
        vm.onIntent(TourIntent.Start)
        assertEquals(tourSteps(deviceReport = false), vm.state.value.steps)
    }

    @Test
    fun `skip ends it and marks it seen`() = withVm { vm, store ->
        vm.onIntent(TourIntent.Start)
        vm.onIntent(TourIntent.Skip)
        assertFalse(vm.state.value.running)
        advanceUntilIdle()
        assertTrue(store.tourSeen.first())
    }

    @Test
    fun `back on the first step leaves the tour`() = withVm { vm, store ->
        vm.onIntent(TourIntent.Start)
        vm.onIntent(TourIntent.Back)
        assertFalse(vm.state.value.running)
        advanceUntilIdle()
        assertTrue(store.tourSeen.first())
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
    fun `an auto tour finished with Done never starts on its own again`() = autoTourOnceThen(TourIntent.Finish)

    @Test
    fun `an auto tour skipped with Y never starts on its own again`() = autoTourOnceThen(TourIntent.Skip)

    @Test
    fun `an auto tour closed with B on its first step never starts on its own again`() = autoTourOnceThen(TourIntent.Back)

    /**
     * First launch: the tour starts on its own and [end] closes it. The next launch, a new view model on the same
     * store, it stays put.
     */
    private fun autoTourOnceThen(end: TourIntent) = runTest(dispatcher) {
        val store = OnboardingStore(InMemoryPreferences())
        val first = TourViewModel(store, autoStart = true)
        advanceUntilIdle()
        first.onIntent(TourIntent.GateChanged(open))
        assertEquals(0, first.state.value.stepIndex)
        first.onIntent(end)
        assertFalse(first.state.value.running)
        advanceUntilIdle()
        assertTrue(store.tourSeen.first())

        val next = TourViewModel(store, autoStart = true)
        advanceUntilIdle()
        next.onIntent(TourIntent.GateChanged(open))
        assertFalse(next.state.value.running)
        assertEquals(true, next.state.value.seen)
    }

    @Test
    fun `next and skip do nothing when the tour isn't running`() = withVm { vm, store ->
        vm.onIntent(TourIntent.Next)
        vm.onIntent(TourIntent.Skip)
        assertNull(vm.state.value.stepIndex)
        advanceUntilIdle()
        assertFalse(store.tourSeen.first())
    }
}
