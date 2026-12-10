package jr.brian.thorsm

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.system.DisplayTopology
import jr.brian.thorsm.ui.panel.ControlPanelRoute
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.trust.TrustPromptRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The control panel on the bottom display, in its own task. Shares [jr.brian.thorsm.data.ScriptRepository] with the
 * top screen through Hilt, so both show the same state. Started on the top display or on a single-screen device it
 * closes, since the top screen shows the panel itself there. It also closes when the second display is turned off in
 * Settings.
 */
@AndroidEntryPoint
class PanelActivity : ComponentActivity() {

    @Inject lateinit var settings: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val currentDisplay = display?.displayId ?: Display.DEFAULT_DISPLAY
        val bottom = DisplayTopology(this).bottomDisplay
        if (bottom == null || currentDisplay == Display.DEFAULT_DISPLAY) {
            AppLog.i(TAG) { "panel on display $currentDisplay, bottom=${bottom?.displayId}; closing" }
            finish()
            return
        }
        lifecycleScope.launch {
            settings.settings.first { !it.useSecondDisplay }
            AppLog.i(TAG) { "second display turned off; closing" }
            finishAndRemoveTask()
        }
        enableEdgeToEdge()
        hideNavigationBar()
        // Starting this activity moved input focus to the bottom display. When the top screen opened it, hand focus
        // back so the gamepad drives the top screen; touching the panel focuses it again.
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_RETURN_FOCUS, false)) returnFocusToTop()
        // B / Back here would close the panel and leave the bottom screen to the launcher until the app comes back to
        // the front. Hand the gamepad back to the top screen instead; the open scripts list still closes first.
        onBackPressedDispatcher.addCallback(this) { returnFocusToTop() }
        setContent {
            ThorSmTheme {
                // Test tags double as resource ids, so adb/uiautomator runs can find controls by tag.
                Box(Modifier.semantics { testTagsAsResourceId = true }) {
                    ControlPanelRoute(Modifier.windowInsetsPadding(WindowInsets.safeDrawing), requestInitialFocus = true)
                    TrustPromptRoute()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_RETURN_FOCUS, false)) returnFocusToTop()
    }

    // Android can bring the bar back while another window has the bottom screen (a dialog, the shade); hide it again.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideNavigationBar()
    }

    /** Keeps the white navigation handle off the bottom screen. A swipe up from the bottom edge shows it for a moment. */
    private fun hideNavigationBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    private fun returnFocusToTop() {
        runCatching {
            MainActivity.startOnTopScreen(
                this,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        }.onFailure { AppLog.w(TAG, it) { "cannot return focus to the top screen" } }
    }

    companion object {
        private const val TAG = "PanelActivity"
        private const val EXTRA_RETURN_FOCUS = "return_focus"

        /** Opens (or brings back) the panel on [displayId], then gives input focus back to the top screen. */
        fun launch(context: Context, displayId: Int) {
            val started = runCatching {
                val opts = ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
                context.startActivity(
                    Intent(context, PanelActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(EXTRA_RETURN_FOCUS, true),
                    opts.toBundle(),
                )
            }
            started.onFailure { AppLog.w(TAG, it) { "cannot open the panel on display $displayId" } }
        }
    }
}
