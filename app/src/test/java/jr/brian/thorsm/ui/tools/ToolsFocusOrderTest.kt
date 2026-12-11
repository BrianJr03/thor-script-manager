package jr.brian.thorsm.ui.tools

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ReportText
import jr.brian.thorsm.data.apps.AppEntry
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.snapshots.SnapshotsIntent
import jr.brian.thorsm.ui.snapshots.SnapshotsTags
import jr.brian.thorsm.ui.snapshots.SnapshotsUiState
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-pad focus in Tools and its pickers: where focus starts while a list loads, where it goes once the list is in,
 * that every row and button can be reached, and that closing a picker puts focus back on the button that opened it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class ToolsFocusOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)

    // Apps picker

    @Test
    fun appsPickerStartsOnCloseWhileLoadingThenMovesToTheFirstApp() {
        var picker by mutableStateOf(AppsPicker(FOLDER))
        kit.setContent { AppsPickerPane(picker, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(ToolsTags.APPS_CLOSE, kit.focused())

        picker = picker.copy(loading = false, installed = APPS)
        rule.waitForIdle()

        assertEquals(ToolsTags.app(APPS.first().packageName), kit.focused())
    }

    @Test
    fun appsPickerWithNoAppsStaysOnClose() {
        var picker by mutableStateOf(AppsPicker(FOLDER))
        kit.setContent { AppsPickerPane(picker, onIntent = {}, onLeaveLeft = {}) }

        picker = picker.copy(loading = false)
        rule.waitForIdle()

        assertEquals(ToolsTags.APPS_CLOSE, kit.focused())
    }

    @Test
    fun appsPickerThatFailedStaysOnCloseAndDownReachesTryAgain() {
        var picker by mutableStateOf(AppsPicker(FOLDER))
        kit.setContent { AppsPickerPane(picker, onIntent = {}, onLeaveLeft = {}) }

        picker = picker.copy(loading = false, error = UiText.Res(R.string.apps_list_canceled))
        rule.waitForIdle()

        rule.onNodeWithTag(ToolsTags.APPS_TRY_AGAIN).assertExists()
        assertEquals(ToolsTags.APPS_CLOSE, kit.focused())
        assertEquals(listOf(ToolsTags.APPS_CLOSE, ToolsTags.APPS_TRY_AGAIN), kit.walk(Key.DirectionDown))
    }

    @Test
    fun appsPickerTryAgainRunsTheListAgainAndKeepsFocusOnClose() {
        var picker by mutableStateOf(AppsPicker(FOLDER, loading = false, error = UiText.Res(R.string.apps_list_canceled)))
        val intents = mutableListOf<ToolsIntent>()
        kit.setContent {
            AppsPickerPane(picker, onIntent = { intent ->
                intents += intent
                if (intent == ToolsIntent.RetryApps) picker = AppsPicker(FOLDER)
            }, onLeaveLeft = {})
        }
        kit.focusTag(ToolsTags.APPS_TRY_AGAIN)

        kit.press(Key.ButtonA)

        assertEquals(listOf<ToolsIntent>(ToolsIntent.RetryApps), intents)
        rule.onNodeWithTag(ToolsTags.APPS_TRY_AGAIN).assertDoesNotExist()
        assertEquals(ToolsTags.APPS_CLOSE, kit.focused())
    }

    @Test
    fun appsPickerDownVisitsEveryApp() {
        kit.setContent { AppsPickerPane(AppsPicker(FOLDER, loading = false, installed = APPS), onIntent = {}, onLeaveLeft = {}) }

        assertEquals(APPS.map { ToolsTags.app(it.packageName) }, kit.walk(Key.DirectionDown))
    }

    @Test
    fun appsPickerUpFromTheFirstAppReachesSaveAndClose() {
        kit.setContent { AppsPickerPane(AppsPicker(FOLDER, loading = false, installed = APPS), onIntent = {}, onLeaveLeft = {}) }

        kit.press(Key.DirectionUp)
        val up = kit.focused()
        assertTrue("Up from the first app went to $up", up == ToolsTags.APPS_SAVE || up == ToolsTags.APPS_CLOSE)
        kit.focusTag(ToolsTags.APPS_SAVE)
        assertEquals(listOf(ToolsTags.APPS_SAVE, ToolsTags.APPS_CLOSE), kit.walk(Key.DirectionRight))
    }

    // Emulators picker

    @Test
    fun emulatorsPickerStartsOnCancelWhileLoadingThenMovesToTheFirstEmulator() {
        var picker by mutableStateOf(emulatorsPicker(loading = true))
        kit.setContent { EmulatorsPickerPane(picker, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(ToolsTags.EMULATORS_CANCEL, kit.focused())

        picker = emulatorsPicker(loading = false)
        rule.waitForIdle()

        assertEquals(ToolsTags.emulator(PreviewData.emulators.first().id), kit.focused())
    }

    @Test
    fun emulatorsPickerWithNoEmulatorsStaysOnCancel() {
        var picker by mutableStateOf(emulatorsPicker(loading = true))
        kit.setContent { EmulatorsPickerPane(picker, onIntent = {}, onLeaveLeft = {}) }

        picker = emulatorsPicker(loading = false).copy(emulators = emptyList(), selected = emptySet(), order = emptyList())
        rule.waitForIdle()

        assertEquals(ToolsTags.EMULATORS_CANCEL, kit.focused())
    }

    @Test
    fun emulatorsPickerDownVisitsEveryEmulator() {
        kit.setContent { EmulatorsPickerPane(emulatorsPicker(loading = false), onIntent = {}, onLeaveLeft = {}) }

        assertEquals(PreviewData.emulators.map { ToolsTags.emulator(it.id) }, kit.walk(Key.DirectionDown))
    }

    @Test
    fun emulatorsPickerWithGamesRightGoesFromTheRowToItsGamesButton() {
        val games = GamesOverview(states = mapOf("ppsspp" to PreviewGames.state))
        kit.setContent { EmulatorsPickerPane(emulatorsPicker(loading = false), onIntent = {}, onLeaveLeft = {}, games = games) }
        val first = PreviewData.emulators.first().id

        assertEquals(listOf(ToolsTags.emulator(first), ToolsTags.emulatorGames(first)), kit.walk(Key.DirectionRight))
    }

    @Test
    fun emulatorsPickerBackFromGamesFocusesThatEmulatorsGamesButton() {
        val back = PreviewData.emulators[2].id
        val games = GamesOverview(states = mapOf(back to PreviewGames.state), focusBack = back)
        kit.setContent { EmulatorsPickerPane(emulatorsPicker(loading = false), onIntent = {}, onLeaveLeft = {}, games = games) }

        assertEquals(ToolsTags.emulatorGames(back), kit.focused())
    }

    // Games picker

    @Test
    fun gamesPickerStartsOnCancelWhileReadingThenMovesToTheFirstGame() {
        val picker = GamesPicker(PreviewGames.emulator)
        var games by mutableStateOf(GamesState("ppsspp", loading = true))
        kit.setContent { GamesPickerPane(GamesPickerView(picker, games), onIntent = {}, onLeaveLeft = {}) }
        assertEquals(ToolsTags.GAMES_CANCEL, kit.focused())

        games = PreviewGames.state
        rule.waitForIdle()

        assertEquals(ToolsTags.game(PreviewGames.rows.first().key), kit.focused())
    }

    @Test
    fun gamesPickerWithNoListStaysOnCancel() {
        val picker = GamesPicker(PreviewGames.emulator)
        var games by mutableStateOf(GamesState("ppsspp", loading = true))
        kit.setContent { GamesPickerPane(GamesPickerView(picker, games), onIntent = {}, onLeaveLeft = {}) }

        games = GamesState("ppsspp", listed = false)
        rule.waitForIdle()

        assertEquals(ToolsTags.GAMES_CANCEL, kit.focused())
    }

    @Test
    fun gamesPickerDownVisitsEveryGame() {
        kit.setContent { GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), PreviewGames.state), onIntent = {}, onLeaveLeft = {}) }

        assertEquals(PreviewGames.rows.map { ToolsTags.game(it.key) }, kit.walk(Key.DirectionDown))
    }

    @Test
    fun gamesPickerUpFromTheFirstGameReachesTheFiltersAndButtons() {
        kit.setContent { GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), PreviewGames.state), onIntent = {}, onLeaveLeft = {}) }

        val up = kit.walk(Key.DirectionUp)

        assertTrue("Up from the first game: $up", up.any { it?.startsWith("tools.chip.games_filter_") == true })
        assertTrue("Up from the first game: $up", ToolsTags.GAMES_CANCEL in up || ToolsTags.GAMES_SAVE in up)
    }

    @Test
    fun gamesPickerLeftFromAGameGoesToTheRail() {
        var left = 0
        kit.setContent {
            GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.emulator), PreviewGames.state), onIntent = {}, onLeaveLeft = { left++ })
        }

        kit.press(Key.DirectionLeft)

        assertEquals(1, left)
    }

    // Games picker with PC containers: Shared 1 (3 games), then Own containers (2).

    private val sharedHeader = ToolsTags.container("containers/0")
    private val ownHeader = ToolsTags.container(ContainerGroup.OWN_CONTAINERS)

    private fun showPcPicker(onIntent: (ToolsIntent) -> Unit = {}) {
        kit.setContent { GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.pcEmulator), PreviewGames.pcState), onIntent = onIntent, onLeaveLeft = {}) }
    }

    @Test
    fun pcGamesPickerDownVisitsHeadersAndGamesInOrder() {
        showPcPicker()
        val rows = PreviewGames.pcRows
        val expected = listOf(sharedHeader) + rows.take(3).map { ToolsTags.game(it.key) } +
            ownHeader + rows.drop(3).sortedBy { it.label }.map { ToolsTags.game(it.key) }

        assertEquals(expected, kit.walk(Key.DirectionDown))
    }

    @Test
    fun pcGamesPickerTriggersJumpBetweenContainerHeaders() {
        showPcPicker()
        assertEquals(sharedHeader, kit.focused())

        kit.press(Key.ButtonR2)
        assertEquals(ownHeader, kit.focused())

        kit.press(Key.ButtonL2)
        assertEquals(sharedHeader, kit.focused())

        kit.focusTag(ToolsTags.game(PreviewGames.pcRows[1].key))
        kit.press(Key.ButtonR2)
        assertEquals(ownHeader, kit.focused())
    }

    @Test
    fun aOnAContainerHeaderTogglesItsWholeContainer() {
        val intents = mutableListOf<ToolsIntent>()
        showPcPicker { intents += it }
        kit.focusTag(sharedHeader)

        kit.press(Key.ButtonA)

        val keys = PreviewGames.pcRows.take(3).map { it.key }
        assertEquals(listOf<ToolsIntent>(ToolsIntent.ToggleContainer(keys)), intents.filterIsInstance<ToolsIntent.ToggleContainer>())
    }

    @Test
    fun gameNativeSteamGameGetsItsOwnHeader() {
        kit.setContent {
            GamesPickerPane(GamesPickerView(GamesPicker(PreviewGames.gameNativeEmulator), PreviewGames.gameNativeState), onIntent = {}, onLeaveLeft = {})
        }

        val (balatro, dogs) = PreviewGames.gameNativeState.rows
        assertEquals(
            listOf(
                ToolsTags.container(balatro.container!!),
                ToolsTags.game(balatro.key),
                ToolsTags.container(ContainerGroup.OWN_CONTAINERS),
                ToolsTags.game(dogs.key),
            ),
            kit.walk(Key.DirectionDown),
        )
    }

    // Report viewer

    @Test
    fun reportViewerStartsOnTheTextAndUpReachesShareAndClose() {
        kit.setContent { ReportViewer(REPORT, shareError = null, onShare = {}, onClose = {}, onLeaveLeft = {}) }
        assertEquals(ToolsTags.REPORT_TEXT, kit.focused())

        kit.press(Key.DirectionUp)
        val up = kit.focused()
        assertTrue("Up from the text went to $up", up == ToolsTags.REPORT_SHARE || up == ToolsTags.REPORT_CLOSE)
        kit.focusTag(ToolsTags.REPORT_SHARE)
        assertEquals(listOf(ToolsTags.REPORT_SHARE, ToolsTags.REPORT_CLOSE), kit.walk(Key.DirectionRight))
    }

    @Test
    fun reportViewerLeftFromTheTextGoesToTheRail() {
        var left = 0
        kit.setContent { ReportViewer(REPORT, shareError = null, onShare = {}, onClose = {}, onLeaveLeft = { left++ }) }

        kit.press(Key.DirectionLeft)

        assertEquals(1, left)
    }

    // Tools home

    @Test
    fun downVisitsEveryCardsButton() {
        kit.setContent {
            ToolsScreen(
                state = saveScriptTools().copy(report = REPORT),
                control = ControlUiState(PreviewData.snapshot),
                onIntent = {},
                onControl = {},
                reportFile = { null },
                onLeaveLeft = {},
                snapshots = SnapshotsUiState(available = true, listed = true),
            )
        }
        kit.focusTag(ToolsTags.OPEN_EMULATORS)

        assertEquals(
            listOf(ToolsTags.OPEN_EMULATORS, SnapshotsTags.OPEN, ToolsTags.RUN_REPORT),
            kit.walk(Key.DirectionDown),
        )
    }

    @Test
    fun watchedEmulatorsCardRightVisitsEveryInstalledEmulatorThenDownReachesChooseEmulators() {
        val watched = PreviewData.emulators.filter { it.id in PreviewData.enabledEmulators }
        val games = GamesOverview(states = watched.associate { it.id to GamesState(it.id, listed = true) })
        kit.setContent {
            WatchedEmulatorsCard(watched, SCRIPT, saved = false, enabled = true, onOpen = {}, games = games)
        }
        val chips = watched.filter { it.installed }.map { ToolsTags.emulatorChip(it.id) }
        kit.focusTag(chips.first())

        assertEquals(chips, kit.walk(Key.DirectionRight))
        kit.press(Key.DirectionDown)
        assertEquals(ToolsTags.OPEN_EMULATORS, kit.focused())
    }

    @Test
    fun backFromAGamesPickerOpenedOnTheCardFocusesThatEmulator() {
        val watched = PreviewData.emulators.filter { it.id in PreviewData.enabledEmulators }
        val back = watched.first { it.installed }.id
        val games = GamesOverview(states = watched.associate { it.id to GamesState(it.id, listed = true) }, focusBack = back)
        kit.setContent {
            WatchedEmulatorsCard(watched, SCRIPT, saved = false, enabled = true, onOpen = {}, games = games)
        }

        assertEquals(ToolsTags.emulatorChip(back), kit.focused())
    }

    // Closing a picker gives focus back to the button that opened it

    @Test
    fun closingTheAppsPickerFocusesChooseAppsAgain() {
        var state by mutableStateOf(ToolsUiState(PreviewData.snapshot))
        showTools({ state }) { intent ->
            state = when (intent) {
                ToolsIntent.OpenApps -> state.copy(local = state.local.copy(apps = AppsPicker(FOLDER)))
                ToolsIntent.CloseApps -> state.copy(local = state.local.copy(apps = null))
                else -> state
            }
        }
        kit.focusTag(ToolsTags.OPEN_APPS)

        kit.press(Key.ButtonA)
        assertEquals(ToolsTags.APPS_CLOSE, kit.focused())
        kit.press(Key.ButtonA)

        assertEquals(ToolsTags.OPEN_APPS, kit.focused())
    }

    @Test
    fun closingTheReportFocusesRunReportAgain() {
        var state by mutableStateOf(ToolsUiState(PreviewData.snapshot, report = REPORT))
        showTools({ state }) { intent ->
            state = when (intent) {
                ToolsIntent.OpenReport -> state.copy(local = state.local.copy(showReport = true))
                ToolsIntent.CloseReport -> state.copy(local = state.local.copy(showReport = false))
                else -> state
            }
        }
        kit.focusTag(ToolsTags.VIEW_REPORT)

        kit.press(Key.ButtonA)
        assertEquals(ToolsTags.REPORT_TEXT, kit.focused())
        kit.focusTag(ToolsTags.REPORT_CLOSE)
        kit.press(Key.ButtonA)

        assertEquals(ToolsTags.RUN_REPORT, kit.focused())
    }

    @Test
    fun closingTheEmulatorsPickerFocusesChooseEmulatorsAgain() {
        var state by mutableStateOf(saveScriptTools())
        showTools({ state }) { intent ->
            state = when (intent) {
                ToolsIntent.OpenEmulators -> state.copy(local = state.local.copy(emulators = emulatorsPicker(loading = false)))
                ToolsIntent.CloseEmulators -> state.copy(local = state.local.copy(emulators = null))
                else -> state
            }
        }
        kit.focusTag(ToolsTags.OPEN_EMULATORS)

        kit.press(Key.ButtonA)
        assertEquals(ToolsTags.emulator(PreviewData.emulators.first().id), kit.focused())
        kit.focusTag(ToolsTags.EMULATORS_CANCEL)
        kit.press(Key.ButtonA)

        assertEquals(ToolsTags.OPEN_EMULATORS, kit.focused())
    }

    @Test
    fun closingTheSnapshotsBrowserFocusesBrowseSnapshotsAgain() {
        var snapshots by mutableStateOf(SnapshotsUiState(available = true, listed = true))
        kit.setContent {
            ToolsScreen(
                state = saveScriptTools(),
                control = ControlUiState(PreviewData.snapshot),
                onIntent = {},
                onControl = {},
                reportFile = { null },
                onLeaveLeft = {},
                snapshots = snapshots,
                onSnapshotsIntent = { intent ->
                    snapshots = when (intent) {
                        SnapshotsIntent.Open -> snapshots.copy(open = true)
                        SnapshotsIntent.Close -> snapshots.copy(open = false)
                        else -> snapshots
                    }
                },
            )
        }
        kit.focusTag(SnapshotsTags.OPEN)

        kit.press(Key.ButtonA)
        assertEquals(SnapshotsTags.CLOSE, kit.focused())
        kit.press(Key.ButtonA)

        assertEquals(SnapshotsTags.OPEN, kit.focused())
    }

    private fun showTools(state: () -> ToolsUiState, onIntent: (ToolsIntent) -> Unit) {
        kit.setContent {
            ToolsScreen(
                state = state(),
                control = ControlUiState(PreviewData.snapshot),
                onIntent = onIntent,
                onControl = {},
                reportFile = { null },
                onLeaveLeft = {},
            )
        }
    }

    private fun saveScriptTools() = ToolsUiState(
        PreviewData.snapshot.copy(profile = SaveScriptProfile),
        watchedEmulators = PreviewData.emulators.filter { it.id in PreviewData.enabledEmulators },
    )

    private fun emulatorsPicker(loading: Boolean) = EmulatorsPicker(
        folder = PreviewData.SAVESCRIPT_FOLDER,
        file = PreviewData.SAVESCRIPT_CONF,
        key = PreviewData.SAVESCRIPT_ENABLED,
        loading = loading,
        emulators = if (loading) emptyList() else PreviewData.emulators,
        selected = if (loading) emptySet() else PreviewData.enabledEmulators,
        order = if (loading) emptyList() else PreviewData.emulators.map { it.id },
    )

    private companion object {
        const val FOLDER = "8.3-16gb"
        const val SCRIPT = "SaveScript"
        val APPS = listOf(
            AppEntry("com.droiddeck.launcher", "DroidDeck"),
            AppEntry("org.ppsspp.ppsspp", "PPSSPP"),
            AppEntry("com.android.settings", "Settings"),
        )
        val REPORT = ReportText(FOLDER, "AYNRAMSCRIPT report\n\n== state\nrunning", 0)
    }
}
