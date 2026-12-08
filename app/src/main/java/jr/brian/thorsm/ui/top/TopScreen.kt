package jr.brian.thorsm.ui.top

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import jr.brian.thorsm.ui.ControlViewModel
import jr.brian.thorsm.ui.active.ActiveScreen
import jr.brian.thorsm.ui.code.CodeScreen
import jr.brian.thorsm.ui.code.CodeViewModel
import jr.brian.thorsm.ui.focus.FocusedBounds
import jr.brian.thorsm.ui.focus.LocalFocusedBounds
import jr.brian.thorsm.ui.focus.LocalInContentPane
import jr.brian.thorsm.ui.focus.verticalFocusTrap
import jr.brian.thorsm.ui.panel.ControlPanelRoute
import jr.brian.thorsm.ui.performance.PerformanceScreen
import jr.brian.thorsm.ui.performance.PerformanceViewModel
import jr.brian.thorsm.ui.settings.SettingsScreen
import jr.brian.thorsm.ui.settings.SettingsViewModel
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.ToolsScreen
import jr.brian.thorsm.ui.tools.ToolsViewModel
import jr.brian.thorsm.ui.versions.VersionsScreen
import jr.brian.thorsm.ui.versions.VersionsViewModel

/**
 * The top screen: a rail (Active · Versions · Performance · Tools · Code · Settings) and the section's content pane.
 * L1/R1 step through the sections; B / Back in the pane returns to the rail. In Code, Y hides the rail (full screen). On a single-screen device the control panel
 * sits on the right ([singleScreen]).
 */
@Composable
fun TopScreen(singleScreen: Boolean, onOpenAllFilesSettings: () -> Unit, modifier: Modifier = Modifier) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = TopSection.fromRoute(entry?.destination?.route) ?: TopSection.ACTIVE
    val railFocus = remember { TopSection.entries.associateWith { FocusRequester() } }
    val tracker = remember { FocusedBounds() }
    val pane = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var paneHasFocus by remember { mutableStateOf(false) }
    // Code's full screen mode (Y): the rail slides away so the file gets the whole width.
    var codeFullscreen by rememberSaveable { mutableStateOf(false) }
    val motion = ThorSmTheme.motion

    fun go(section: TopSection) {
        if (section == current) return
        codeFullscreen = false
        tracker.lastInPane = null
        nav.navigateToSection(section)
    }
    fun focusRail() {
        runCatching { railFocus.getValue(current).requestFocus() }
    }

    // B, from the inside out: the content pane goes to the rail, and the rail of any other section goes to Active.
    // On Active's rail B leaves the app. (Dialogs and Code's full screen register later, so they come first.)
    // Sections replace each other in the back stack, so NavHost's own back handling never steps in.
    BackHandler(enabled = !paneHasFocus && current != TopSection.ACTIVE) {
        go(TopSection.ACTIVE)
        runCatching { railFocus.getValue(TopSection.ACTIVE).requestFocus() }
    }
    BackHandler(enabled = paneHasFocus) { focusRail() }
    LaunchedEffect(Unit) { focusRail() }
    LaunchedEffect(current) { if (current != TopSection.CODE) codeFullscreen = false }

    CompositionLocalProvider(LocalFocusedBounds provides tracker) {
        Row(
            modifier
                .fillMaxSize()
                .background(ThorSmTheme.colors.bg)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .onPreviewKeyEvent { e ->
                    val target = when (e.key) {
                        Key.ButtonL1, Key.PageUp -> current.previous()
                        Key.ButtonR1, Key.PageDown -> current.next()
                        else -> return@onPreviewKeyEvent false
                    }
                    if (e.type == KeyEventType.KeyDown) {
                        go(target)
                        runCatching { railFocus.getValue(target).requestFocus() }
                    }
                    true
                },
        ) {
            AnimatedVisibility(
                visible = !codeFullscreen,
                enter = expandHorizontally(motion.standard()) + fadeIn(motion.standard()),
                exit = shrinkHorizontally(motion.standard()) + fadeOut(motion.standard()),
            ) {
                Rail(
                    current = current,
                    focusRequesters = railFocus,
                    onSelect = ::go,
                    // Back to the control last used in this section, else the pane's first control (top-left). A plain
                    // Right move would pick whatever sits level with the rail item, e.g. Tools' last button.
                    onRight = {
                        if (!tracker.returnToPane() && runCatching { pane.requestFocus() }.isFailure) {
                            focusManager.moveFocus(FocusDirection.Right)
                        }
                    },
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onFocusChanged { paneHasFocus = it.hasFocus }
                    .focusRequester(pane)
                    .verticalFocusTrap(),
            ) {
                CompositionLocalProvider(LocalInContentPane provides true) {
                    SectionsHost(
                        nav,
                        singleScreen = singleScreen,
                        codeFullscreen = codeFullscreen,
                        onToggleCodeFullscreen = { codeFullscreen = !codeFullscreen },
                        // With the rail hidden there is nothing to the left to go to.
                        onLeaveLeft = { if (!codeFullscreen) focusRail() },
                        onOpenVersions = { go(TopSection.VERSIONS) },
                        onOpenAllFilesSettings = onOpenAllFilesSettings,
                    )
                }
            }
            if (singleScreen) {
                ControlPanelRoute(Modifier.width(ThorSmTheme.spacing.sidePanelWidth).fillMaxHeight(), inline = true)
            }
        }
    }
}

private fun NavHostController.navigateToSection(section: TopSection) {
    navigate(section.route) {
        // Replace the current section rather than stacking it, so the back stack is always one entry.
        popUpTo(graph.id) {
            inclusive = true
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun SectionsHost(
    nav: NavHostController,
    singleScreen: Boolean,
    codeFullscreen: Boolean,
    onToggleCodeFullscreen: () -> Unit,
    onLeaveLeft: () -> Unit,
    onOpenVersions: () -> Unit,
    onOpenAllFilesSettings: () -> Unit,
) {
    // No transitions: a cross-fade keeps the new pane from taking focus until it ends, so D-pad Right right after
    // L1/R1 did nothing. Switching sections on a gamepad should be instant anyway.
    NavHost(
        navController = nav,
        startDestination = TopSection.ACTIVE.route,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) {
        composable(TopSection.ACTIVE.route) {
            val vm: ControlViewModel = hiltViewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            ActiveScreen(state, vm::onIntent, onOpenVersions, onLeaveLeft)
        }
        composable(TopSection.VERSIONS.route) {
            val vm: VersionsViewModel = hiltViewModel()
            val control: ControlViewModel = hiltViewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val controlState by control.state.collectAsStateWithLifecycle()
            VersionsScreen(state, controlState, vm::onIntent, control::onIntent, onLeaveLeft)
        }
        composable(TopSection.PERFORMANCE.route) {
            val vm: PerformanceViewModel = hiltViewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            PerformanceScreen(state, vm::onIntent, onLeaveLeft)
        }
        composable(TopSection.TOOLS.route) {
            val vm: ToolsViewModel = hiltViewModel()
            val control: ControlViewModel = hiltViewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val controlState by control.state.collectAsStateWithLifecycle()
            ToolsScreen(state, controlState, vm::onIntent, control::onIntent, vm::reportFile, onLeaveLeft)
        }
        composable(TopSection.CODE.route) {
            val vm: CodeViewModel = hiltViewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            CodeScreen(
                state = state,
                onIntent = vm::onIntent,
                inlineExplanation = singleScreen,
                fullscreen = codeFullscreen,
                onToggleFullscreen = onToggleCodeFullscreen,
                onLeaveLeft = onLeaveLeft,
            )
        }
        composable(TopSection.SETTINGS.route) {
            val vm: SettingsViewModel = hiltViewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            SettingsScreen(state, vm::onIntent, onOpenAllFilesSettings, onLeaveLeft)
        }
    }
}
