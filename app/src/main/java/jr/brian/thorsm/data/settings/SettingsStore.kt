package jr.brian.thorsm.data.settings

import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.ScriptProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Which package the install dialog selects first. */
enum class DefaultPackage(@param:StringRes val labelRes: Int) {
    AUTO(R.string.settings_default_package_auto),
    MATCH_RAM(R.string.settings_default_package_ram);

    /** The variant of [profile] this choice stands for on a device with [memTotalKb] of RAM. */
    fun variantKey(profile: ScriptProfile, memTotalKb: Long): String? = when (this) {
        AUTO -> profile.autoVariant
        MATCH_RAM -> profile.variantForMemTotal(memTotalKb)
    }
}

data class AppSettings(
    val defaultPackage: DefaultPackage = DefaultPackage.AUTO,
    val livePollSeconds: Int = DEFAULT_LIVE_POLL_SECONDS,
    /** ThorSM uses the bottom display (control panel, Code's explanations). Off: it stays on the top screen only. */
    val useSecondDisplay: Boolean = true,
    /** A notification when a new AynRamScript release is out (checked in the background every few hours). */
    val releaseAlerts: Boolean = false,
) {
    companion object {
        const val DEFAULT_LIVE_POLL_SECONDS = 3
        val LIVE_POLL_CHOICES = listOf(1, 3, 5, 10)
    }
}

@Singleton
class SettingsStore @Inject constructor(private val store: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        AppSettings(
            defaultPackage = DefaultPackage.entries.firstOrNull { it.name == prefs[DEFAULT_PACKAGE] } ?: DefaultPackage.AUTO,
            livePollSeconds = prefs[LIVE_POLL] ?: AppSettings.DEFAULT_LIVE_POLL_SECONDS,
            useSecondDisplay = prefs[SECOND_DISPLAY] ?: true,
            releaseAlerts = prefs[RELEASE_ALERTS] ?: false,
        )
    }

    suspend fun setDefaultPackage(value: DefaultPackage) {
        store.edit { it[DEFAULT_PACKAGE] = value.name }
    }

    suspend fun setLivePollSeconds(seconds: Int) {
        store.edit { it[LIVE_POLL] = seconds }
    }

    suspend fun setUseSecondDisplay(enabled: Boolean) {
        store.edit { it[SECOND_DISPLAY] = enabled }
    }

    suspend fun setReleaseAlerts(enabled: Boolean) {
        store.edit { it[RELEASE_ALERTS] = enabled }
    }

    private companion object {
        val DEFAULT_PACKAGE = stringPreferencesKey("default_package")
        val LIVE_POLL = intPreferencesKey("live_poll_seconds")
        val SECOND_DISPLAY = booleanPreferencesKey("use_second_display")
        val RELEASE_ALERTS = booleanPreferencesKey("script_release_alerts")
    }
}
