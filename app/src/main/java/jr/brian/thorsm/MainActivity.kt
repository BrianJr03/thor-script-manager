package jr.brian.thorsm

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.games.GamesListStarter
import jr.brian.thorsm.system.DisplayTopology
import jr.brian.thorsm.ui.StorageGate
import jr.brian.thorsm.ui.focus.FocusedBounds
import jr.brian.thorsm.ui.focus.LocalFocusedBounds
import jr.brian.thorsm.ui.focus.LocalRightStickScroll
import jr.brian.thorsm.ui.focus.RightStickScroll
import jr.brian.thorsm.ui.onboarding.TourGate
import jr.brian.thorsm.ui.onboarding.TourHost
import jr.brian.thorsm.ui.onboarding.TourIntent
import jr.brian.thorsm.ui.onboarding.TourViewModel
import jr.brian.thorsm.ui.profileViewModel
import jr.brian.thorsm.ui.settings.SettingsIntent
import jr.brian.thorsm.ui.settings.SettingsViewModel
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.ScriptSwitcherViewModel
import jr.brian.thorsm.ui.top.SectionRequest
import jr.brian.thorsm.ui.top.TopScreen
import jr.brian.thorsm.ui.top.TopSection
import jr.brian.thorsm.ui.trust.TrustPromptRoute
import jr.brian.thorsm.ui.trust.TrustPromptViewModel
import jr.brian.thorsm.ui.update.AppUpdateDialog
import jr.brian.thorsm.ui.update.AppUpdateViewModel
import jr.brian.thorsm.ui.update.showsDialog
import javax.inject.Inject

/**
 * The top screen. Moves itself to display 0 if it was launched elsewhere (like Command Panel's MainActivity), then
 * opens the control panel on the bottom display. On a single-screen device the panel is part of [TopScreen]. With the
 * second display turned off in Settings the bottom screen is left alone: everything the panel shows is on the top screen.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** A place to open from outside (a release alert opens its script's page in Browse); cleared once shown. */
    private var request by mutableStateOf<SectionRequest?>(null)

    /** Debug builds: bumped by [EXTRA_DEBUG_TOUR] to start the onboarding tour, like Replay tour in Settings. */
    private var debugTourRequests by mutableIntStateOf(0)

    /** Right-stick scrolling for long text (release notes); fed by [dispatchGenericMotionEvent]. */
    private val rightStick = RightStickScroll()

    /**
     * The last focused control, shared by [TopScreen] and the dialogs hosted beside it (the update dialog, the trust
     * prompt), so those dialogs give focus back to the control that opened them.
     */
    private val focusTracker = FocusedBounds()

    @Inject lateinit var gamesLists: GamesListStarter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // SaveScript's games list, whichever script is selected, so the screens can say when games need choosing. Here
        // rather than in the Application, so the background release check never runs it.
        gamesLists.start()
        val currentDisplay = display?.displayId ?: Display.DEFAULT_DISPLAY
        AppLog.i(TAG) { "onCreate on display $currentDisplay" }
        if (currentDisplay != Display.DEFAULT_DISPLAY) {
            val moved = runCatching {
                val opts = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
                startActivity(
                    Intent(this, MainActivity::class.java).putExtras(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    opts.toBundle(),
                )
            }.isSuccess
            AppLog.i(TAG) { "relaunch on display 0 requested=$moved" }
            finish()
            return
        }
        if (savedInstanceState == null) openRequested(intent)
        enableEdgeToEdge()
        val bottom = DisplayTopology(this).bottomDisplay
        setContent {
            CompositionLocalProvider(LocalRightStickScroll provides rightStick, LocalFocusedBounds provides focusTracker) {
                ThorSmTheme {
                    // Test tags double as resource ids, so adb/uiautomator runs can find controls by tag.
                    Box(Modifier.semantics { testTagsAsResourceId = true }) {
                        val switcher: ScriptSwitcherViewModel = hiltViewModel()
                        val profile by switcher.activeProfile.collectAsStateWithLifecycle()
                        val vm = profileViewModel<SettingsViewModel, SettingsViewModel.Factory>(profile.id) { factory, id -> factory.create(id) }
                        val state by vm.state.collectAsStateWithLifecycle()
                        val useSecondDisplay by vm.useSecondDisplay.collectAsStateWithLifecycle()
                        // The panel closes itself when the setting goes off (PanelActivity watches it).
                        LaunchedEffect(useSecondDisplay) {
                            if (bottom != null && useSecondDisplay == true) PanelActivity.launch(this@MainActivity, bottom.displayId)
                        }
                        LifecycleResumeEffect(Unit) {
                            vm.onIntent(SettingsIntent.Refresh)
                            onPauseOrDispose {}
                        }
                        val snapshot = state.snapshot
                        // Checks for a newer ThorSM on launch (release builds, at most every few hours) and offers it.
                        val updates: AppUpdateViewModel = hiltViewModel()
                        val updateState by updates.state.collectAsStateWithLifecycle()
                        val trust: TrustPromptViewModel = hiltViewModel()
                        val trustState by trust.state.collectAsStateWithLifecycle()
                        val tour: TourViewModel = hiltViewModel()
                        val tourState by tour.state.collectAsStateWithLifecycle()
                        val storageGate = snapshot.loaded && !snapshot.storageGranted
                        // The tour waits for the storage gate and hides while the update dialog or a trust prompt is up.
                        val gate = TourGate(
                            storageReady = snapshot.loaded && snapshot.storageGranted,
                            updateDialogUp = updateState.showsDialog,
                            trustPromptUp = trustState.request != null,
                        )
                        LaunchedEffect(gate) { tour.onIntent(TourIntent.GateChanged(gate)) }
                        val deviceReport = profile.deviceReportUrl != null
                        LaunchedEffect(deviceReport) { tour.onIntent(TourIntent.ScriptChanged(deviceReport)) }
                        LaunchedEffect(debugTourRequests) { if (debugTourRequests > 0) tour.onIntent(TourIntent.Start) }
                        if (storageGate) {
                            StorageGate(
                                rootAvailable = snapshot.rootAvailable == true,
                                onGrantWithRoot = { vm.onIntent(SettingsIntent.GrantStorage(packageName)) },
                                onOpenSettings = ::openAllFilesSettings,
                            )
                        } else {
                            TourHost(tourState, tour::onIntent) {
                                TopScreen(
                                    singleScreen = bottom == null,
                                    hasSecondDisplay = bottom != null,
                                    // Code explains the focused line on the bottom screen; without it, under the code.
                                    inlineExplanation = bottom == null || useSecondDisplay == false,
                                    onOpenAllFilesSettings = ::openAllFilesSettings,
                                    request = request,
                                    onRequestHandled = { request = null },
                                    tourActive = tourState.running,
                                    tourSection = tourState.currentStep?.section,
                                    focusTracker = focusTracker,
                                    onReplayTour = { tour.onIntent(TourIntent.Start) },
                                )
                            }
                        }
                        AppUpdateDialog(updateState, updates::onIntent)
                        // Whichever section is open: a command from any screen can ask about a version ThorSM didn't install.
                        TrustPromptRoute()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequested(intent)
    }

    // Reads the right stick for scrolling, then lets the event through so the left stick and D-pad still move focus.
    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        rightStick.feed(ev, window.decorView)
        return super.dispatchGenericMotionEvent(ev)
    }

    // A dialog or another app took the input, so the stick's release won't reach this window.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) rightStick.release()
    }

    /** Opens the section [intent] names, if any. A release alert names Browse and its script; it never switches scripts. */
    private fun openRequested(intent: Intent?) {
        SectionRequest.of(
            intent?.getStringExtra(EXTRA_SECTION),
            intent?.getStringExtra(EXTRA_BROWSE_PROFILE),
            gamesPicker = intent?.getBooleanExtra(EXTRA_GAMES_PICKER, false) == true,
        )?.let { request = it }
        if (BuildConfig.DEBUG && intent?.getBooleanExtra(EXTRA_DEBUG_TOUR, false) == true) debugTourRequests++
    }

    private fun openAllFilesSettings() {
        val forApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts(SCHEME_PACKAGE, packageName, null))
        runCatching { startActivity(forApp) }
            .recoverCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
            .onFailure { AppLog.w(TAG, it) { "cannot open all-files access settings" } }
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val SCHEME_PACKAGE = "package"
        private const val EXTRA_SECTION = "jr.brian.thorsm.extra.SECTION"
        // The same key alerts from 1.3.0 used, so one still on screen opens that script's page.
        private const val EXTRA_BROWSE_PROFILE = "jr.brian.thorsm.extra.PROFILE"
        private const val EXTRA_GAMES_PICKER = "jr.brian.thorsm.extra.GAMES_PICKER"
        // Debug builds only: `adb shell am start -n <package>/jr.brian.thorsm.MainActivity --ez <this> true`.
        private const val EXTRA_DEBUG_TOUR = "jr.brian.thorsm.extra.DEBUG_TOUR"

        /**
         * Starts [intent] (one of ThorSM's screens) on the top screen, the default display, also from the bottom screen:
         * without a display Android starts it, or moves the running one, onto the caller's display.
         */
        fun startOnTopScreen(context: Context, intent: Intent) {
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
            context.startActivity(intent, options.toBundle())
        }

        /**
         * Opens ThorSM on [section] (or brings it forward and goes there). For Browse, [browseProfileId] names the script
         * whose page to show; the active script stays as it is. With [gamesPicker], a games picker opens there and keeps
         * the focus ([SectionRequest.gamesPicker]). From the bottom screen, start it with [startOnTopScreen].
         */
        fun openSectionIntent(
            context: Context,
            section: TopSection,
            browseProfileId: String? = null,
            gamesPicker: Boolean = false,
        ): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_SECTION, section.name)
                .apply { browseProfileId?.let { putExtra(EXTRA_BROWSE_PROFILE, it) } }
                .apply { if (gamesPicker) putExtra(EXTRA_GAMES_PICKER, true) }
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
