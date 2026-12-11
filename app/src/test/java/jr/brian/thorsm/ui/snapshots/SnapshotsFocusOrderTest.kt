package jr.brian.thorsm.ui.snapshots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-pad focus in the snapshot browser: Close while the list is made, then the first emulator; every emulator and
 * snapshot in reach; B and All emulators back to the emulator that was open.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class SnapshotsFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)

    private var state by mutableStateOf(SnapshotsUiState())

    /** The browser, with the steps of the view model that move between emulators and snapshots. */
    private fun showPane(initial: SnapshotsUiState) {
        state = initial
        kit.setContent {
            SnapshotsPane(state, SCRIPT, onIntent = ::reduce, onLeaveLeft = {})
        }
    }

    private val sent = mutableListOf<SnapshotsIntent>()

    private fun reduce(intent: SnapshotsIntent) {
        sent += intent
        state = when (intent) {
            is SnapshotsIntent.SelectEmulator -> state.copy(selected = state.emulators.first { it.id == intent.emulator })
            SnapshotsIntent.Back -> state.selected?.let { state.copy(selected = null, focusBack = it.id) } ?: state.copy(open = false)
            SnapshotsIntent.FocusReturned -> state.copy(focusBack = null)
            is SnapshotsIntent.AskRestore -> state.copy(confirm = state.selected?.snapshots?.first { it.id == intent.id })
            SnapshotsIntent.CancelRestore -> state.copy(confirm = null)
            else -> state
        }
    }

    @Test
    fun startsOnCloseWhileTheListIsMadeThenMovesToTheFirstEmulator() {
        showPane(OPEN.copy(loading = true, emulators = emptyList()))
        assertEquals(SnapshotsTags.CLOSE, kit.focused())

        state = OPEN
        rule.waitForIdle()

        assertEquals(SnapshotsTags.emulator(EMULATORS.first().id), kit.focused())
    }

    @Test
    fun aUserWhoMovedOnWhileTheListIsMadeKeepsTheirPlace() {
        showPane(OPEN.copy(loading = true, emulators = emptyList(), outcome = OUTCOME))
        kit.focusText(DISMISS)

        state = OPEN.copy(outcome = OUTCOME)
        rule.waitForIdle()

        assertEquals(DISMISS, kit.focused())
    }

    @Test
    fun withNoSnapshotsStaysOnClose() {
        showPane(OPEN.copy(loading = true, emulators = emptyList()))

        state = OPEN.copy(emulators = emptyList())
        rule.waitForIdle()

        assertEquals(SnapshotsTags.CLOSE, kit.focused())
    }

    @Test
    fun downVisitsEveryEmulatorAndUpGoesBackToTheHeader() {
        showPane(OPEN)

        assertEquals(EMULATORS.map { SnapshotsTags.emulator(it.id) }, kit.walk(Key.DirectionDown))
        kit.focusTag(SnapshotsTags.emulator(EMULATORS.first().id))
        kit.press(Key.DirectionUp)
        assertTrue(kit.focused() in listOf(SnapshotsTags.CLOSE, SnapshotsTags.REFRESH))
    }

    @Test
    fun anEmulatorOpensOnItsNewestSnapshotAndDownVisitsEverySnapshot() {
        val emulator = PreviewSnapshots.emulator
        showPane(OPEN)
        kit.focusTag(SnapshotsTags.emulator(emulator.id))

        kit.press(Key.ButtonA)

        assertEquals(emulator.snapshots.map { SnapshotsTags.snapshot(it.id) }, kit.walk(Key.DirectionDown))
        kit.focusTag(SnapshotsTags.snapshot(emulator.snapshots.first().id))
        kit.press(Key.DirectionUp)
        assertTrue(kit.focused() in listOf(SnapshotsTags.ALL_EMULATORS, SnapshotsTags.REFRESH))
    }

    @Test
    fun allEmulatorsGoesBackToTheEmulatorThatWasOpen() {
        val emulator = PreviewSnapshots.emulator
        showPane(OPEN)
        kit.focusTag(SnapshotsTags.emulator(emulator.id))
        kit.press(Key.ButtonA)

        kit.focusTag(SnapshotsTags.ALL_EMULATORS)
        kit.press(Key.ButtonA)

        assertEquals(SnapshotsTags.emulator(emulator.id), kit.focused())
    }

    /** The dialog is a window of its own, so the row keeps the pane's focus underneath it. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun restoreOpensOnCancelAndCancelGoesBackToTheSnapshot() {
        val emulator = PreviewSnapshots.emulator
        val first = SnapshotsTags.snapshot(emulator.snapshots.first().id)
        showPane(OPEN.copy(selected = emulator))

        kit.press(Key.ButtonA)
        rule.onNode(hasText(CANCEL) and isFocused()).assertExists()
        rule.onNode(hasText(CANCEL) and isFocused()).performKeyInput { pressKey(Key.ButtonA) }
        rule.waitForIdle()

        assertEquals(null, state.confirm)
        assertEquals(first, kit.focused())
    }

    // Copy save to…

    @Test
    fun xOnAPcSnapshotOpensCopySave() {
        showPane(PreviewCopy.state)
        rule.waitForIdle()
        val snapshot = PreviewCopy.state.selected!!.snapshots.first().id
        assertEquals(SnapshotsTags.snapshot(snapshot), kit.focused())

        kit.press(Key.ButtonX)

        assertEquals(listOf<SnapshotsIntent>(SnapshotsIntent.OpenCopy(snapshot)), sent.filterIsInstance<SnapshotsIntent.OpenCopy>())
    }

    @Test
    fun eachCopyStepStartsOnItsFirstRowAndDownVisitsThemAll() {
        showPane(PreviewCopy.state.copy(copy = PreviewCopy.flow))
        rule.waitForIdle()
        val games = PreviewCopy.flow.games.map { SnapshotsTags.copyGame(it.key) }
        assertEquals(games, kit.walk(Key.DirectionDown))

        state = state.copy(copy = PreviewCopy.flowContainer)
        rule.waitForIdle()
        val containers = (PreviewCopy.flowContainer.containers as CopyContainers.Ready).containers.map { SnapshotsTags.copyContainer(it.id) }
        assertEquals(containers.first(), kit.focused())
    }

    @Test
    fun startOnTheReviewAsksToCopy() {
        showPane(PreviewCopy.state.copy(copy = PreviewCopy.flowReview))
        rule.waitForIdle()
        assertTrue(kit.focused()?.startsWith("snapshots.row.copy_file_") == true)

        kit.press(Key.ButtonStart)

        assertTrue(SnapshotsIntent.AskCopy in sent)
    }

    @Test
    fun aRefusedReviewStaysOnBack() {
        showPane(PreviewCopy.state.copy(copy = PreviewCopy.flowRefused))
        rule.waitForIdle()

        assertEquals(SnapshotsTags.COPY_BACK, kit.focused())
    }

    private companion object {
        const val SCRIPT = "SaveScript"
        const val CANCEL = "Cancel"
        const val DISMISS = "Dismiss"
        val OUTCOME = CommandOutcome.Done("v0.1.4", SaveScriptCommands.RESTORE, StatusFile(null, "restore: dolphin put back", false, ""))
        val EMULATORS = PreviewSnapshots.emulators
        val OPEN = SnapshotsUiState(available = true, folder = "v0.1.4", open = true, listed = true, emulators = EMULATORS)
    }
}
