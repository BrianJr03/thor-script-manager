package jr.brian.thorsm.ui.active

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import jr.brian.thorsm.R
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.data.settings.StartMode
import jr.brian.thorsm.domain.StartNewVersion
import jr.brian.thorsm.ui.CommandPlacement
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.tools.ToolsTags
import jr.brian.thorsm.ui.tools.ToolsUiState
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-pad focus on Active (AynRamScript, a result banner and a "not running yet" notice): Down reaches every card, Right
 * every command, Left at the edge goes to the rail, and a card that goes away hands focus to the next control.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class ActiveFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dismiss = context.getString(R.string.action_dismiss)
    private val hide = context.getString(R.string.action_hide)

    private var state by mutableStateOf(ControlUiState())
    private var leftToRail = 0

    private val commands = CommandPlacement.active(SNAPSHOT.profile, SNAPSHOT.active.autostart).map { ActiveTags.command(it.id) }
    private val notice = StartNewVersion.newerInstalledThanActive(SNAPSHOT.versions, SNAPSHOT.active, SNAPSHOT.profile)!!
    private val startNotice = context.getString(R.string.start_new_confirm, notice.folder)

    private fun showActive(snapshot: ScriptSnapshot = SNAPSHOT.copy(lastOutcome = OUTCOME), startMode: StartMode = StartMode.PLUS) {
        state = ControlUiState(snapshot, notRunningYet = notice, startMode = startMode)
        kit.setContent {
            ActiveScreen(
                state = state,
                onIntent = ::reduce,
                tools = ToolsUiState(state.snapshot),
                onToolsIntent = {},
                onOpenBrowse = {},
                onLeaveLeft = { leftToRail++ },
            )
        }
    }

    private fun reduce(intent: ControlIntent) {
        state = when (intent) {
            ControlIntent.DismissOutcome -> state.copy(snapshot = state.snapshot.copy(lastOutcome = null))
            is ControlIntent.HideNotRunningYet -> state.copy(notRunningYet = null)
            else -> state
        }
    }

    @Test
    fun downVisitsEveryCardFromTheBannerToLiveMemory() {
        showActive()
        kit.focusText(dismiss)

        val expected = listOf(
            dismiss,
            startNotice,
            ToolsTags.OPEN_APPS,
            commands.first(),
            ActiveTags.ACTIVE_CARD,
            ActiveTags.LAST_RAN,
            ActiveTags.LIVE_MEMORY,
        )
        assertEquals(expected, kit.walk(Key.DirectionDown))
    }

    @Test
    fun rightVisitsEveryCommand() {
        showActive()
        kit.focusTag(commands.first())

        assertEquals(commands, kit.walk(Key.DirectionRight))
    }

    @Test
    fun oneStartInPlusByDefaultThenStop() {
        showActive()
        kit.focusTag(commands.first())

        assertEquals(
            listOf(AynRamScriptCommands.START_PLUS, AynRamScriptCommands.STOP).map { ActiveTags.command(it.id) },
            kit.walk(Key.DirectionRight).take(2),
        )
    }

    @Test
    fun basicModeShowsItsStartInTheSamePlace() {
        showActive(startMode = StartMode.BASIC)
        val start = ActiveTags.command(AynRamScriptCommands.START.id)
        kit.focusTag(start)

        val walked = kit.walk(Key.DirectionRight)

        assertEquals(listOf(start, ActiveTags.command(AynRamScriptCommands.STOP.id)), walked.take(2))
        assertEquals(commands.size, walked.size)
        assertFalse(ActiveTags.command(AynRamScriptCommands.START_PLUS.id) in walked)
    }

    @Test
    fun leftFromTheFirstCommandGoesToTheRail() {
        showActive()
        kit.focusTag(commands.first())

        kit.press(Key.DirectionLeft)

        assertEquals(1, leftToRail)
    }

    @Test
    fun dismissingTheBannerMovesFocusToTheNextControl() {
        showActive()
        kit.focusText(dismiss)

        kit.press(Key.ButtonA)

        assertEquals(null, state.snapshot.lastOutcome)
        assertEquals(startNotice, kit.focused())
    }

    @Test
    fun hidingTheNoticeMovesFocusToTheNextControl() {
        showActive(SNAPSHOT)
        kit.focusText(hide)

        kit.press(Key.ButtonA)

        assertEquals(null, state.notRunningYet)
        assertEquals(ToolsTags.OPEN_APPS, kit.focused())
    }

    @Test
    fun nothingInstalledOffersBrowse() {
        val none = SNAPSHOT.copy(versions = emptyList(), active = SNAPSHOT.active.copy(activeFolder = null, lastRanFolder = null))
        kit.setContent {
            ActiveScreen(ControlUiState(none), {}, ToolsUiState(none), {}, onOpenBrowse = {}, onLeaveLeft = {})
        }
        kit.focusTag(ActiveTags.OPEN_BROWSE)

        assertEquals(listOf(ActiveTags.OPEN_BROWSE, ActiveTags.LIVE_MEMORY), kit.walk(Key.DirectionDown))
    }

    private companion object {
        val SNAPSHOT = PreviewData.snapshot
        val OUTCOME = CommandOutcome.Done("8.3-16gb", AynRamScriptCommands.START_PLUS, StatusFile(null, "running", false, ""))
    }
}
