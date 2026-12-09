package jr.brian.thorsm.data.update

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.thorsm.BuildConfig
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.github.AppRelease
import jr.brian.thorsm.data.github.AppVersion
import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.root.RootShell
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Where a check or an install stands. */
sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Available(val release: AppRelease) : UpdateStatus
    data class Downloading(val release: AppRelease, val bytes: Long, val total: Long) : UpdateStatus
    /** The APK is downloaded; Android's installer was opened (no root shell). */
    data class WaitingForInstaller(val release: AppRelease, val apk: File) : UpdateStatus
    /** [duringInstall]: the download or install failed, as opposed to a check. */
    data class Failed(val reason: String, val duringInstall: Boolean = false) : UpdateStatus
}

data class AppUpdateState(
    val status: UpdateStatus = UpdateStatus.Idle,
    /** "Later" on the update dialog: hidden until the next launch or the next manual check. */
    val dismissed: Boolean = false,
)

/**
 * Checks ThorSM's own GitHub releases and installs a newer APK: through the root shell (`pm install -r`, then the app
 * is started again) when there is one, else with Android's package installer. Release builds check on launch, at most
 * every [AUTO_CHECK_INTERVAL_MS]; Settings can check any time.
 */
@Singleton
class AppUpdateRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val github: GitHubReleasesClient,
    private val root: RootShell,
    private val store: DataStore<Preferences>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    private val _state = MutableStateFlow(AppUpdateState())
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    /** Only the release build updates itself; a debug build has another package name and would install beside it. */
    val canInstall: Boolean get() = !BuildConfig.DEBUG

    suspend fun checkOnLaunch() {
        if (!canInstall) return
        val last = store.data.first()[LAST_CHECK] ?: 0L
        if (System.currentTimeMillis() - last < AUTO_CHECK_INTERVAL_MS) return
        check()
    }

    suspend fun check() {
        _state.update { it.copy(status = UpdateStatus.Checking, dismissed = false) }
        github.latestAppRelease()
            .onSuccess { release ->
                store.edit { it[LAST_CHECK] = System.currentTimeMillis() }
                val newer = AppVersion.isNewer(release.version, BuildConfig.VERSION_NAME)
                _state.update { it.copy(status = if (newer) UpdateStatus.Available(release) else UpdateStatus.UpToDate) }
            }
            .onFailure { e ->
                AppLog.w(TAG, e) { "update check failed" }
                _state.update { it.copy(status = UpdateStatus.Failed(e.message ?: e.javaClass.simpleName)) }
            }
    }

    fun dismiss() {
        _state.update { it.copy(dismissed = true) }
    }

    /**
     * Downloads [release]'s APK and installs it. With the root shell this replaces the app in place and starts it again;
     * otherwise it returns the APK for Android's installer ([UpdateStatus.WaitingForInstaller]).
     */
    suspend fun install(release: AppRelease) {
        val apk = File(context.cacheDir, "$UPDATE_DIR/${release.apkName}")
        _state.update { it.copy(status = UpdateStatus.Downloading(release, 0, release.apkSize)) }
        val downloaded = github.download(release.apkUrl, apk) { bytes, total ->
            _state.update { it.copy(status = UpdateStatus.Downloading(release, bytes, total)) }
        }
        downloaded.onFailure { e ->
            _state.update { it.copy(status = UpdateStatus.Failed(e.message ?: e.javaClass.simpleName, duringInstall = true)) }
            return
        }
        if (root.isAvailable()) {
            withContext(io) { apk.setReadable(true, false) }
            // pm install stops this app; the same root shell then starts it again.
            val component = "${context.packageName}/${MAIN_ACTIVITY}"
            val output = root.exec("pm install -r ${ShellSafe.quote(apk.absolutePath)} && am start -n $component")
            // Still running here means pm install refused (it ends this process when it works). Its first output line
            // ("Failure [INSTALL_FAILED_...]") is the reason.
            val reason = output.fold({ it.lineSequence().firstOrNull().orEmpty() }, { it.message.orEmpty() })
            AppLog.w(TAG) { "pm install did not replace the app: $reason" }
            _state.update { it.copy(status = UpdateStatus.Failed(reason, duringInstall = true)) }
        } else {
            _state.update { it.copy(status = UpdateStatus.WaitingForInstaller(release, apk)) }
        }
    }

    private companion object {
        const val TAG = "AppUpdate"
        const val UPDATE_DIR = "updates"
        const val MAIN_ACTIVITY = "jr.brian.thorsm.MainActivity"
        const val AUTO_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
        val LAST_CHECK = longPreferencesKey("app_update_last_check")
    }
}
