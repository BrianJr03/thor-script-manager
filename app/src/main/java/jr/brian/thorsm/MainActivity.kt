package jr.brian.thorsm

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.system.DisplayTopology
import jr.brian.thorsm.ui.StorageGate
import jr.brian.thorsm.ui.profileViewModel
import jr.brian.thorsm.ui.settings.SettingsIntent
import jr.brian.thorsm.ui.settings.SettingsViewModel
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.ScriptSwitcherViewModel
import jr.brian.thorsm.ui.top.TopScreen
import jr.brian.thorsm.ui.top.TopSection
import jr.brian.thorsm.ui.update.AppUpdateDialog
import jr.brian.thorsm.ui.update.AppUpdateViewModel
import kotlinx.coroutines.launch

/**
 * The top screen. Moves itself to display 0 if it was launched elsewhere (like Command Panel's MainActivity), then
 * opens the control panel on the bottom display. On a single-screen device the panel is part of [TopScreen]. With the
 * second display turned off in Settings the bottom screen is left alone: everything the panel shows is on the top screen.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var activeProfile: ActiveProfileStore

    /** A section to open from outside (a release alert opens Versions); cleared once [TopScreen] shows it. */
    private var requestedSection by mutableStateOf<TopSection?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            ThorSmTheme {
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
                if (snapshot.loaded && !snapshot.storageGranted) {
                    StorageGate(
                        rootAvailable = snapshot.rootAvailable == true,
                        onGrantWithRoot = { vm.onIntent(SettingsIntent.GrantStorage(packageName)) },
                        onOpenSettings = ::openAllFilesSettings,
                    )
                } else {
                    TopScreen(
                        singleScreen = bottom == null,
                        hasSecondDisplay = bottom != null,
                        // Code explains the focused line on the bottom screen; without it, under the code.
                        inlineExplanation = bottom == null || useSecondDisplay == false,
                        onOpenAllFilesSettings = ::openAllFilesSettings,
                        requestedSection = requestedSection,
                        onSectionRequestHandled = { requestedSection = null },
                    )
                }
                // Checks for a newer ThorSM on launch (release builds, at most every few hours) and offers it.
                val updates: AppUpdateViewModel = hiltViewModel()
                val updateState by updates.state.collectAsStateWithLifecycle()
                AppUpdateDialog(updateState, updates::onIntent)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequested(intent)
    }

    /** Switches to the script and section [intent] names, if any (a release alert names both). */
    private fun openRequested(intent: Intent?) {
        intent?.getStringExtra(EXTRA_PROFILE)?.let { id -> lifecycleScope.launch { activeProfile.select(id) } }
        sectionOf(intent)?.let { requestedSection = it }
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
        private const val EXTRA_PROFILE = "jr.brian.thorsm.extra.PROFILE"

        /** Opens ThorSM on [section] (or brings it forward and switches to it), on [profileId]'s script when given. */
        fun openSectionIntent(context: Context, section: TopSection, profileId: String? = null): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_SECTION, section.name)
                .apply { profileId?.let { putExtra(EXTRA_PROFILE, it) } }
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        private fun sectionOf(intent: Intent?): TopSection? =
            intent?.getStringExtra(EXTRA_SECTION)?.let { name -> TopSection.entries.firstOrNull { it.name == name } }
    }
}
