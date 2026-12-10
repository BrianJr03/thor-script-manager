package jr.brian.thorsm.ui.panel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.settings.StartMode
import jr.brian.thorsm.ui.CommandPlacement
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.ScriptOption
import jr.brian.thorsm.ui.top.ScriptSwitcherIntent
import jr.brian.thorsm.ui.top.ScriptSwitcherUiState
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-pad focus on the control panel (the bottom screen's size): where it starts, Right along the big buttons, Up to
 * the graph and the scripts, and through the scripts list once it opens.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class PanelFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)

    private var state by mutableStateOf(ControlUiState())
    private var scripts by mutableStateOf(ScriptSwitcherUiState(SCRIPTS.first().id, SCRIPTS))

    private val grid = CommandPlacement.panelGrid(CommandPlacement.panel(PreviewData.snapshot.profile))
    private val buttons = grid.buttons.map { PanelTags.command(it.id) } + listOfNotNull(PanelTags.MORE.takeIf { grid.more.isNotEmpty() })

    private fun showPanel(initial: ControlUiState) {
        state = initial
        kit.setContent {
            Box(Modifier.size(BOTTOM_WIDTH, BOTTOM_HEIGHT)) {
                ControlPanel(state, onIntent = {}, scripts = scripts, onScriptsIntent = ::reduce, requestInitialFocus = true)
            }
        }
    }

    private fun reduce(intent: ScriptSwitcherIntent) {
        scripts = when (intent) {
            ScriptSwitcherIntent.Toggle -> scripts.copy(open = !scripts.open)
            ScriptSwitcherIntent.Close -> scripts.copy(open = false)
            is ScriptSwitcherIntent.Select -> scripts.copy(activeId = intent.profileId, open = false)
            else -> scripts
        }
    }

    @Test
    fun startsOnTheFirstCommandWhenTheScriptIsAlreadyRead() {
        showPanel(ControlUiState(PreviewData.snapshot))

        assertEquals(buttons.first(), kit.focused())
    }

    @Test
    fun startsOnTheFirstCommandOnceTheScriptIsRead() {
        showPanel(ControlUiState())
        assertEquals(null, kit.focused())

        state = ControlUiState(PreviewData.snapshot)
        rule.waitForIdle()

        assertEquals(buttons.first(), kit.focused())
    }

    @Test
    fun withNothingInstalledStartsOnTheScripts() {
        val none = PreviewData.snapshot.copy(versions = emptyList(), active = PreviewData.snapshot.active.copy(activeFolder = null, lastRanFolder = null))
        showPanel(ControlUiState(none))

        assertEquals(PanelTags.SCRIPTS, kit.focused())
    }

    @Test
    fun focusIsGivenOnceOnly() {
        showPanel(ControlUiState(PreviewData.snapshot))
        kit.focusTag(PanelTags.SCRIPTS)

        state = ControlUiState()
        rule.waitForIdle()
        state = ControlUiState(PreviewData.snapshot)
        rule.waitForIdle()

        assertEquals(PanelTags.SCRIPTS, kit.focused())
    }

    @Test
    fun rightVisitsEveryButtonAndUpGoesToTheGraphThenTheScripts() {
        showPanel(ControlUiState(PreviewData.snapshot))

        assertEquals(buttons, kit.walk(Key.DirectionRight))
        kit.focusTag(buttons.first())
        assertEquals(listOf(buttons.first(), PanelTags.MEMORY, PanelTags.SCRIPTS), kit.walk(Key.DirectionUp))
    }

    @Test
    fun theButtonsAreOneStartThenStopAndReportInEitherMode() {
        showPanel(ControlUiState(PreviewData.snapshot))
        assertEquals(listOf(AynRamScriptCommands.START_PLUS, AynRamScriptCommands.STOP, AynRamScriptCommands.REPORT).map { PanelTags.command(it.id) }, buttons)
        assertEquals(buttons, kit.walk(Key.DirectionRight))

        state = ControlUiState(PreviewData.snapshot, startMode = StartMode.BASIC)
        rule.waitForIdle()
        val basic = listOf(AynRamScriptCommands.START, AynRamScriptCommands.STOP, AynRamScriptCommands.REPORT).map { PanelTags.command(it.id) }
        kit.focusTag(basic.first())

        assertEquals(basic, kit.walk(Key.DirectionRight))
    }

    @Test
    fun theOpenScriptsListIsWalkedDownAndBackClosesItOnTheHeader() {
        showPanel(ControlUiState(PreviewData.snapshot))
        kit.focusTag(PanelTags.SCRIPTS)

        kit.press(Key.ButtonA)
        assertEquals(listOf(PanelTags.SCRIPTS) + SCRIPTS.map { PanelTags.script(it.id) }, kit.walk(Key.DirectionDown).take(1 + SCRIPTS.size))

        kit.focusTag(PanelTags.script(SCRIPTS.last().id))
        kit.press(Key.ButtonA)
        assertEquals(PanelTags.SCRIPTS, kit.focused())
    }

    private companion object {
        val SCRIPTS = listOf(
            ScriptOption("aynramscript", "AynRamScript", running = true, version = "8.3-16gb"),
            ScriptOption("savescript", "SaveScript", running = false, version = "v0.1.0"),
        )
        val BOTTOM_WIDTH = 1240.dp
        val BOTTOM_HEIGHT = 600.dp
    }
}
