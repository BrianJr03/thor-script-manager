package jr.brian.thorsm.ui.top

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.ui.ControlViewModel
import jr.brian.thorsm.ui.active.ActiveScreen
import jr.brian.thorsm.ui.apps.AppBackupsViewModel
import jr.brian.thorsm.ui.browse.BrowseIntent
import jr.brian.thorsm.ui.browse.BrowseRoute
import jr.brian.thorsm.ui.browse.BrowseViewModel
import jr.brian.thorsm.ui.code.CodeScreen
import jr.brian.thorsm.ui.code.CodeViewModel
import jr.brian.thorsm.ui.components.LocalCanSwitchScripts
import jr.brian.thorsm.ui.components.LocalFullscreen
import jr.brian.thorsm.ui.focus.FocusedBounds
import jr.brian.thorsm.ui.focus.LocalFocusKeys
import jr.brian.thorsm.ui.focus.LocalFocusedBounds
import jr.brian.thorsm.ui.focus.LocalInContentPane
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.onboarding.TourSpot
import jr.brian.thorsm.ui.onboarding.tourPane
import jr.brian.thorsm.ui.onboarding.tourTarget
import jr.brian.thorsm.ui.panel.ControlPanelRoute
import jr.brian.thorsm.ui.performance.PerformanceIntent
import jr.brian.thorsm.ui.performance.PerformanceScreen
import jr.brian.thorsm.ui.performance.PerformanceViewModel
import jr.brian.thorsm.ui.profileViewModel
import jr.brian.thorsm.ui.settings.SettingsScreen
import jr.brian.thorsm.ui.settings.SettingsViewModel
import jr.brian.thorsm.ui.snapshots.SnapshotsViewModel
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.LocalDetailsOnBottomScreen
import jr.brian.thorsm.ui.tools.ToolsScreen
import jr.brian.thorsm.ui.tools.ToolsViewModel
import jr.brian.thorsm.ui.tools.sync.SyncViewModel
import jr.brian.thorsm.ui.uninstall.UninstallScreen
import jr.brian.thorsm.ui.update.AppUpdateViewModel

/**
 * The top screen: a rail ([TopSection], A to Z then Uninstall, only those the selected script supports) and the
 * section's content pane. With more than one script, the rail's switcher picks which one the screens show; each
 * script keeps its own ViewModels and scroll positions. Up/Down on the rail only move along it; A (or a tap) opens the
 * section. Each section remembers the control last used in it: Right or A on the rail, and L1/R1 (which step through
 * the sections), land there, else on the section's first control. L2/R2 show the previous / next script (where the
 * focused control doesn't use them itself). B / Back in the pane returns to the rail. Y hides
 * the rail (full screen) in any
 * section; Left at the content's edge brings it back. On a single-screen device the control panel
 * sits on the right ([singleScreen]). [request] opens a section from outside (a notification opens a script's page in
 * Browse, without switching scripts), and [onRequestHandled] clears it.
 *
 * While the onboarding tour runs ([tourActive]) the screen shows [tourSection] when the step names one; when the tour
 * ends it goes back to the section it was on and puts focus back where it was (the rail item, or the section's last
 * used control). [onReplayTour] starts the tour again (Settings' Replay tour).
 *
 * [focusTracker] is the activity's, so dialogs hosted beside this screen (the update dialog, the trust prompt) can give
 * focus back to the control that opened them.
 */
@Composable
fun TopScreen(
    singleScreen: Boolean,
    hasSecondDisplay: Boolean,
    inlineExplanation: Boolean,
    onOpenAllFilesSettings: () -> Unit,
    modifier: Modifier = Modifier,
    request: SectionRequest? = null,
    onRequestHandled: () -> Unit = {},
    tourActive: Boolean = false,
    tourSection: TopSection? = null,
    focusTracker: FocusedBounds = remember { FocusedBounds() },
    onReplayTour: () -> Unit = {},
) {
    val switcherVm: ScriptSwitcherViewModel = hiltViewModel()
    // Browse keeps its own script (the one whose page is open), separate from the active one.
    val browse: BrowseViewModel = hiltViewModel()
    val switcher by switcherVm.state.collectAsStateWithLifecycle()
    val profile by switcherVm.activeProfile.collectAsStateWithLifecycle()
    val sections = remember(profile) { TopSection.visibleFor(profile.capabilities) }
    var chosen by rememberSaveable { mutableStateOf(TopSection.ACTIVE) }
    // A section the selected script doesn't support (after a switch) shows Active instead.
    val current = if (chosen in sections) chosen else TopSection.ACTIVE
    val railFocus = remember { TopSection.entries.associateWith { FocusRequester() } }
    val tracker = focusTracker
    // Back to the control last used in a section, by a key that outlives its controls (only the shown one is composed).
    val sectionFocus = remember { SectionFocus(tracker) }
    val focusManager = LocalFocusManager.current
    var paneHasFocus by remember { mutableStateOf(false) }
    // Full screen (Y, in any section): the rail slides away and the content gets the whole width. Left at the left
    // edge of the content brings it back.
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var focusRailWhenShown by remember { mutableStateOf(false) }
    var focusPaneSoon by remember { mutableIntStateOf(0) }
    var screenHasFocus by remember { mutableStateOf(false) }
    var tourReturn by remember { mutableStateOf<TourReturnPoint?>(null) }
    var focusAfterScriptSwitch by remember { mutableStateOf(false) }
    val motion = ThorSmTheme.motion

    // The rail keeps the first `::go` it gets, so [go] reads the shown section through [select], never [current].
    val shownSection = rememberUpdatedState(current)
    val select = remember {
        SectionSelect({ shownSection.value }) { section ->
            sectionFocus.show(section)
            chosen = section
        }
    }
    // Also when the script switch put Active in place of a section it doesn't have.
    SideEffect { sectionFocus.show(current) }

    fun go(section: TopSection) = select.select(section)
    fun focusRail() {
        railFocus.getValue(current).requestFocusOrLog(TAG) { "the rail's $current item" }
    }
    // The shown section's last used control, else its first one (top-left). False when the pane has nothing to focus.
    fun focusPane(): Boolean = sectionFocus.enter()
    // Focus in the pane stays there while its controls are replaced (see [SectionFocus.hold]).
    fun goHoldingFocus(section: TopSection) {
        if (paneHasFocus && section != shownSection.value) sectionFocus.hold()
        go(section)
    }
    // A section that is about to be composed: into its content once it is there.
    fun openAndEnter(section: TopSection) {
        goHoldingFocus(section)
        focusPaneSoon++
    }
    fun toggleFullscreen() {
        fullscreen = !fullscreen
        // The rail is about to disappear with the focus on it: hand focus to the content.
        if (fullscreen && !paneHasFocus) focusPaneSoon++
    }
    fun showRail() {
        fullscreen = false
        focusRailWhenShown = true
    }
    // L2/R2. The shown controls become the other script's, so the pane holds focus until they are there; then focus
    // goes to the rail's section, as after a switch from the dialog (into the content in full screen).
    fun switchScript(forward: Boolean) {
        if (screenHasFocus) {
            sectionFocus.hold()
            focusAfterScriptSwitch = true
        }
        switcherVm.onIntent(if (forward) ScriptSwitcherIntent.Next else ScriptSwitcherIntent.Previous)
    }

    // B, from the inside out: the content pane goes to the rail, and the rail of any other section goes to Active.
    // On Active's rail B leaves the app. (Dialogs and Code's full screen register later, so they come first.)
    BackHandler(enabled = !paneHasFocus && current != TopSection.ACTIVE) {
        go(TopSection.ACTIVE)
        railFocus.getValue(TopSection.ACTIVE).requestFocusOrLog(TAG) { "the rail's Active item" }
    }
    BackHandler(enabled = paneHasFocus) { focusRail() }
    // Registered after the two above, so B leaves full screen before anything else.
    BackHandler(enabled = fullscreen) { fullscreen = false }
    LaunchedEffect(Unit) { focusRail() }
    // Another script's controls replace this one's: forget the control focus was on, so Right from the rail doesn't
    // reach for one that is gone.
    LaunchedEffect(profile.id) {
        sectionFocus.forget()
        tracker.rect = null
        chosen = current
        if (focusAfterScriptSwitch) {
            withFrameNanos { }
            // Cleared only now: a quick second L2/R2 cancels this run, and the next one still moves focus.
            focusAfterScriptSwitch = false
            if (!fullscreen) focusRail() else if (!focusPane()) showRail()
        }
    }
    LaunchedEffect(request) {
        val asked = request ?: return@LaunchedEffect
        // Focus stays on the rail: the page opens without taking it.
        asked.browseProfileId?.let { browse.onIntent(BrowseIntent.Open(it, focusPage = false)) }
        go(asked.section)
        // The section's own rail item: [current] in this effect is still the section before [go]. A games picker the
        // bottom screen asked for takes focus itself as it opens, so the rail leaves it there.
        if (!asked.gamesPicker) {
            if (fullscreen) {
                showRail()
            } else {
                railFocus.getValue(asked.section).requestFocusOrLog(TAG) { "the rail's ${asked.section} item" }
            }
        }
        onRequestHandled()
    }
    // The rail's items only exist again once it is composed; focus them a frame later.
    LaunchedEffect(fullscreen, focusRailWhenShown) {
        if (!fullscreen && focusRailWhenShown) {
            withFrameNanos { }
            focusRail()
            focusRailWhenShown = false
        }
    }
    LaunchedEffect(focusPaneSoon) {
        if (focusPaneSoon > 0) {
            withFrameNanos { }
            // Nothing to focus in the new section: the rail's item rather than wherever Android puts it.
            if (!focusPane() && !fullscreen) focusRail()
        }
    }
    // Before the step's section below: where to come back to once the tour ends.
    LaunchedEffect(tourActive) {
        if (tourActive) {
            if (tourReturn == null) tourReturn = TourReturnPoint(current, paneHasFocus)
            return@LaunchedEffect
        }
        val back = tourReturn ?: return@LaunchedEffect
        tourReturn = null
        withFrameNanos { }
        // The tour never took focus and stayed on this section: focus is still where it was.
        if (!back.needsRestore(shownSection.value, screenHasFocus)) return@LaunchedEffect
        goHoldingFocus(back.section)
        withFrameNanos { }
        if (!back.inPane || !focusPane()) {
            railFocus.getValue(back.section).requestFocusOrLog(TAG) { "the rail's ${back.section} item" }
        }
    }
    LaunchedEffect(tourActive, tourSection) {
        if (!tourActive || tourSection == null) return@LaunchedEffect
        tourReturn?.let { if (tourSection != it.section) tourReturn = it.copy(left = true) }
        goHoldingFocus(tourSection)
    }

    CompositionLocalProvider(LocalFocusedBounds provides tracker, LocalFocusKeys provides sectionFocus.keys) {
        Row(
            modifier
                .fillMaxSize()
                .background(ThorSmTheme.colors.bg)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .onFocusChanged { screenHasFocus = it.hasFocus }
                .onPreviewKeyEvent { e ->
                    val target = when (e.key) {
                        Key.ButtonL1, Key.PageUp -> current.previousIn(sections)
                        Key.ButtonR1, Key.PageDown -> current.nextIn(sections)
                        else -> return@onPreviewKeyEvent false
                    }
                    // Focus stays in the content: the new section's last used control, else its first.
                    if (e.type == KeyEventType.KeyDown) openAndEnter(target)
                    true
                }
                // Y and L2/R2 after the focused item had its chance, so a screen can still give them its own meaning
                // (Code and the games picker jump with L2/R2).
                .onKeyEvent { e ->
                    when (e.key) {
                        Key.ButtonY -> if (e.type == KeyEventType.KeyDown) toggleFullscreen()
                        Key.ButtonL2, Key.ButtonR2 -> {
                            // One script (nothing to switch to), or the list of scripts is open.
                            if (!switcher.visible || switcher.open) return@onKeyEvent false
                            if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                                switchScript(forward = e.key == Key.ButtonR2)
                            }
                        }
                        else -> return@onKeyEvent false
                    }
                    true
                },
        ) {
            AnimatedVisibility(
                visible = !fullscreen,
                enter = expandHorizontally(motion.standard()) + fadeIn(motion.standard()),
                exit = shrinkHorizontally(motion.standard()) + fadeOut(motion.standard()),
            ) {
                Rail(
                    modifier = Modifier.tourTarget(TourSpot.RAIL),
                    current = current,
                    sections = sections,
                    focusRequesters = railFocus,
                    onSelect = ::go,
                    onOpen = ::openAndEnter,
                    // Back to the control last used in this section, else the pane's first control (top-left). A plain
                    // Right move would pick whatever sits level with the rail item, e.g. Tools' last button.
                    onRight = { if (!focusPane()) focusManager.moveFocus(FocusDirection.Right) },
                    switcher = switcher.active?.takeIf { switcher.visible }?.let { option ->
                        { pillModifier ->
                            ScriptSwitcherPill(
                                option,
                                onOpen = { switcherVm.onIntent(ScriptSwitcherIntent.Open) },
                                modifier = pillModifier.tourTarget(TourSpot.SWITCHER),
                                othersRunning = switcher.othersRunning,
                            )
                        }
                    },
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onFocusChanged { paneHasFocus = it.hasFocus }
                    .tourPane()
                    .sectionFocusPane(sectionFocus),
            ) {
                CompositionLocalProvider(
                    LocalInContentPane provides true,
                    LocalFullscreen provides fullscreen,
                    LocalCanSwitchScripts provides switcher.visible,
                    // The games picker's and the snapshot browser's details go where Code's explanations go.
                    LocalDetailsOnBottomScreen provides !inlineExplanation,
                ) {
                    SectionsHost(
                        current,
                        profileId = profile.id,
                        inlineExplanation = inlineExplanation,
                        hasSecondDisplay = hasSecondDisplay,
                        // Left at the content's edge: to the rail, bringing it back first in full screen.
                        onLeaveLeft = { if (fullscreen) showRail() else focusRail() },
                        // The active script's page in Browse, with focus on it.
                        onOpenBrowse = {
                            browse.onIntent(BrowseIntent.Open(profile.id))
                            go(TopSection.BROWSE)
                        },
                        onOpenAllFilesSettings = onOpenAllFilesSettings,
                        onReplayTour = onReplayTour,
                    )
                }
            }
            if (singleScreen) {
                ControlPanelRoute(
                    Modifier.width(ThorSmTheme.spacing.sidePanelWidth).fillMaxHeight().tourTarget(TourSpot.PANEL),
                    inline = true,
                )
            }
        }
    }
    if (switcher.open) {
        ScriptSwitcherDialog(
            options = switcher.options,
            activeId = switcher.activeId,
            onSelect = { switcherVm.onIntent(ScriptSwitcherIntent.Select(it)) },
            onDismiss = { switcherVm.onIntent(ScriptSwitcherIntent.Close) },
        )
    }
}

@Composable
private fun SectionsHost(
    current: TopSection,
    profileId: String,
    inlineExplanation: Boolean,
    hasSecondDisplay: Boolean,
    onLeaveLeft: () -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenAllFilesSettings: () -> Unit,
    onReplayTour: () -> Unit,
) {
    // Only the current section is composed, with no transition: during even a zero-length NavHost transition both
    // sections drew for a frame, so titles overlapped. The view models belong to the activity, so a section shows its
    // last state right away instead of an empty one while it loads again. The holder keeps each section's scroll, per
    // script. The view models are per script too ([profileViewModel]), so a switch shows the other script's state.
    // Browse isn't tied to the active script: one entry, so Make active on a page keeps the page and its focus.
    val holder = rememberSaveableStateHolder()
    val stateKey = if (current == TopSection.BROWSE) current.route else "$profileId/${current.route}"
    holder.SaveableStateProvider(stateKey) {
        when (current) {
            TopSection.ACTIVE -> {
                val vm = profileViewModel<ControlViewModel, ControlViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val tools = profileViewModel<ToolsViewModel, ToolsViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val snapshots = profileViewModel<SnapshotsViewModel, SnapshotsViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val state by vm.state.collectAsStateWithLifecycle()
                val toolsState by tools.state.collectAsStateWithLifecycle()
                val snapshotsState by snapshots.state.collectAsStateWithLifecycle()
                val appBackups = profileViewModel<AppBackupsViewModel, AppBackupsViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val appBackupsState by appBackups.state.collectAsStateWithLifecycle()
                ActiveScreen(
                    state = state,
                    onIntent = vm::onIntent,
                    tools = toolsState,
                    onToolsIntent = tools::onIntent,
                    onOpenBrowse = onOpenBrowse,
                    onLeaveLeft = onLeaveLeft,
                    snapshots = snapshotsState,
                    onSnapshotsIntent = snapshots::onIntent,
                    appBackups = appBackupsState,
                    onAppBackupsIntent = appBackups::onIntent,
                )
            }
            TopSection.BROWSE -> BrowseRoute(onLeaveLeft)
            TopSection.PERFORMANCE -> {
                val vm = profileViewModel<PerformanceViewModel, PerformanceViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val state by vm.state.collectAsStateWithLifecycle()
                // The log grows while the script runs; read it again each time the section opens.
                LaunchedEffect(Unit) { vm.onIntent(PerformanceIntent.Reload) }
                PerformanceScreen(state, vm::onIntent, onLeaveLeft)
            }
            TopSection.TOOLS -> {
                val vm = profileViewModel<ToolsViewModel, ToolsViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val control = profileViewModel<ControlViewModel, ControlViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val snapshots = profileViewModel<SnapshotsViewModel, SnapshotsViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val state by vm.state.collectAsStateWithLifecycle()
                val controlState by control.state.collectAsStateWithLifecycle()
                val snapshotsState by snapshots.state.collectAsStateWithLifecycle()
                val appBackups = profileViewModel<AppBackupsViewModel, AppBackupsViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val appBackupsState by appBackups.state.collectAsStateWithLifecycle()
                val sync = profileViewModel<SyncViewModel, SyncViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val syncState by sync.state.collectAsStateWithLifecycle()
                ToolsScreen(
                    state, controlState, vm::onIntent, control::onIntent, vm::reportFile, onLeaveLeft,
                    snapshots = snapshotsState, onSnapshotsIntent = snapshots::onIntent,
                    appBackups = appBackupsState, onAppBackupsIntent = appBackups::onIntent,
                    sync = syncState, onSyncIntent = sync::onIntent,
                )
            }
            TopSection.UNINSTALL -> {
                val vm = profileViewModel<ControlViewModel, ControlViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val state by vm.state.collectAsStateWithLifecycle()
                UninstallScreen(state, vm::onIntent, onLeaveLeft)
            }
            TopSection.CODE -> {
                val vm = profileViewModel<CodeViewModel, CodeViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val state by vm.state.collectAsStateWithLifecycle()
                CodeScreen(
                    state = state,
                    onIntent = vm::onIntent,
                    inlineExplanation = inlineExplanation,
                    onLeaveLeft = onLeaveLeft,
                )
            }
            TopSection.SETTINGS -> {
                val vm = profileViewModel<SettingsViewModel, SettingsViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
                val updates: AppUpdateViewModel = hiltViewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                val updateState by updates.state.collectAsStateWithLifecycle()
                SettingsScreen(
                    state = state,
                    onIntent = vm::onIntent,
                    onOpenAllFilesSettings = onOpenAllFilesSettings,
                    hasSecondDisplay = hasSecondDisplay,
                    updateState = updateState,
                    canInstallUpdates = updates.canInstall,
                    onUpdateIntent = updates::onIntent,
                    onLeaveLeft = onLeaveLeft,
                    onReplayTour = onReplayTour,
                )
            }
        }
    }
}

private const val TAG = "TopScreen"
