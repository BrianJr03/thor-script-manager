package jr.brian.thorsm

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import jr.brian.thorsm.data.alerts.ReleaseAlertScheduler
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class ThorSmApp : Application() {

    @Inject lateinit var settings: SettingsStore
    @Inject lateinit var releaseAlerts: ReleaseAlertScheduler
    @Inject lateinit var registry: ProfileRegistry
    @Inject @AppScope lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Keeps the background release check in step with the settings (also after a restore or an update): it runs
        // while any script has release alerts on.
        scope.launch {
            settings.anyReleaseAlerts(registry.profiles.map { it.id }).distinctUntilChanged().collect(releaseAlerts::apply)
        }
    }
}
