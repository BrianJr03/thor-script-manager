package jr.brian.thorsm

import android.app.ActivityOptions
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.system.DisplayTopology
import jr.brian.thorsm.ui.StorageGate
import jr.brian.thorsm.ui.settings.SettingsIntent
import jr.brian.thorsm.ui.settings.SettingsViewModel
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.TopScreen
import jr.brian.thorsm.ui.update.AppUpdateDialog
import jr.brian.thorsm.ui.update.AppUpdateViewModel

/**
 * The top screen. Moves itself to display 0 if it was launched elsewhere (like Command Panel's MainActivity), then
 * opens the control panel on the bottom display. On a single-screen device the panel is part of [TopScreen]. With the
 * second display turned off in Settings the bottom screen is left alone: everything the panel shows is on the top screen.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val currentDisplay = display?.displayId ?: Display.DEFAULT_DISPLAY
        AppLog.i(TAG) { "onCreate on display $currentDisplay" }
        if (currentDisplay != Display.DEFAULT_DISPLAY) {
            val moved = runCatching {
                val opts = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
                startActivity(
                    Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    opts.toBundle(),
                )
            }.isSuccess
            AppLog.i(TAG) { "relaunch on display 0 requested=$moved" }
            finish()
            return
        }
        enableEdgeToEdge()
        val bottom = DisplayTopology(this).bottomDisplay
        setContent {
            ThorSmTheme {
                val vm: SettingsViewModel = hiltViewModel()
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
                    )
                }
                // Checks for a newer ThorSM on launch (release builds, at most every few hours) and offers it.
                val updates: AppUpdateViewModel = hiltViewModel()
                val updateState by updates.state.collectAsStateWithLifecycle()
                AppUpdateDialog(updateState, updates::onIntent)
            }
        }
    }

    private fun openAllFilesSettings() {
        val forApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts(SCHEME_PACKAGE, packageName, null))
        runCatching { startActivity(forApp) }
            .recoverCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
            .onFailure { AppLog.w(TAG, it) { "cannot open all-files access settings" } }
    }

    private companion object {
        const val TAG = "MainActivity"
        const val SCHEME_PACKAGE = "package"
    }
}
