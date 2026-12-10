package jr.brian.thorsm.data.settings

import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.ScriptProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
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

/**
 * The mode Start runs a script in, for a script whose starts come in more than one mode ([key] is the start command's
 * mode). Plus is the default: the mode AynRamScript recommends.
 */
enum class StartMode(val key: String, @param:StringRes val labelRes: Int) {
    PLUS(AynRamScriptCommands.MODE_PLUS, R.string.mode_plus),
    BASIC(AynRamScriptCommands.MODE_BASIC, R.string.mode_basic),
}

data class AppSettings(
    val defaultPackage: DefaultPackage = DefaultPackage.AUTO,
    val livePollSeconds: Int = DEFAULT_LIVE_POLL_SECONDS,
    /** ThorSM uses the bottom display (control panel, Code's explanations). Off: it stays on the top screen only. */
    val useSecondDisplay: Boolean = true,
    /** A notification when a new release of the script is out (checked in the background every few hours). */
    val releaseAlerts: Boolean = false,
    /** Start the script again when the status check finds it stopped unexpectedly. */
    val restartIfStopped: Boolean = false,
    /** The mode Start runs the script in, when it has more than one. */
    val startMode: StartMode = StartMode.PLUS,
    /** Start skips the script's own window (menu), in versions that can. Off by default. */
    val startWithoutMenu: Boolean = false,
) {
    companion object {
        const val DEFAULT_LIVE_POLL_SECONDS = 3
        val LIVE_POLL_CHOICES = listOf(1, 3, 5, 10)
    }
}

/**
 * The app's settings. Live poll and the second display are app-wide; the default package and release alerts belong to
 * a script profile ([ProfileKeys]), and [settings] shows the active profile's.
 */
@Singleton
class SettingsStore @Inject constructor(
    private val store: DataStore<Preferences>,
    private val activeProfile: ActiveProfileStore,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val settings: Flow<AppSettings> = activeProfile.active.flatMapLatest { settingsFor(it.id) }

    /** The settings with [profileId]'s per-script values. */
    fun settingsFor(profileId: String): Flow<AppSettings> {
        val keys = ProfileKeys(profileId)
        return store.data.map { prefs ->
            AppSettings(
                defaultPackage = DefaultPackage.entries.firstOrNull { it.name == prefs[keys.defaultPackage] } ?: DefaultPackage.AUTO,
                livePollSeconds = prefs[LIVE_POLL] ?: AppSettings.DEFAULT_LIVE_POLL_SECONDS,
                useSecondDisplay = prefs[SECOND_DISPLAY] ?: true,
                releaseAlerts = prefs[keys.releaseAlerts] ?: false,
                restartIfStopped = prefs[keys.restartIfStopped] ?: false,
                startMode = StartMode.entries.firstOrNull { it.name == prefs[keys.startMode] } ?: StartMode.PLUS,
                startWithoutMenu = prefs[keys.startWithoutMenu] ?: false,
            )
        }
    }

    /** True while any of [profileIds] has release alerts on. */
    fun anyReleaseAlerts(profileIds: List<String>): Flow<Boolean> {
        val keys = profileIds.map { ProfileKeys(it).releaseAlerts }
        return store.data.map { prefs -> keys.any { prefs[it] == true } }
    }

    suspend fun setDefaultPackage(value: DefaultPackage, profileId: String = activeProfile.activeId) {
        store.edit { it[ProfileKeys(profileId).defaultPackage] = value.name }
    }

    suspend fun setLivePollSeconds(seconds: Int) {
        store.edit { it[LIVE_POLL] = seconds }
    }

    suspend fun setUseSecondDisplay(enabled: Boolean) {
        store.edit { it[SECOND_DISPLAY] = enabled }
    }

    suspend fun setReleaseAlerts(enabled: Boolean, profileId: String = activeProfile.activeId) {
        store.edit { it[ProfileKeys(profileId).releaseAlerts] = enabled }
    }

    /** The tag of [profileId]'s version whose "isn't running yet" notice was hidden; null when none was. */
    fun hiddenNotRunningTag(profileId: String): Flow<String?> {
        val key = ProfileKeys(profileId).hideNotRunningTag
        return store.data.map { it[key] }.distinctUntilChanged()
    }

    /** Hides [profileId]'s "isn't running yet" notice for [tag] and older; a newer version shows it again. */
    suspend fun hideNotRunning(profileId: String, tag: String) {
        store.edit { it[ProfileKeys(profileId).hideNotRunningTag] = tag }
    }

    /** Whether [profileId] restarts when it stops unexpectedly, as it is now. */
    suspend fun restartIfStopped(profileId: String): Boolean = store.data.first()[ProfileKeys(profileId).restartIfStopped] ?: false

    suspend fun setRestartIfStopped(enabled: Boolean, profileId: String = activeProfile.activeId) {
        store.edit { it[ProfileKeys(profileId).restartIfStopped] = enabled }
    }

    /** The mode [profileId]'s Start runs in. */
    fun startMode(profileId: String): Flow<StartMode> = settingsFor(profileId).map { it.startMode }.distinctUntilChanged()

    suspend fun setStartMode(value: StartMode, profileId: String = activeProfile.activeId) {
        store.edit { it[ProfileKeys(profileId).startMode] = value.name }
    }

    /** Whether [profileId]'s starts skip its window, as it is now. */
    suspend fun startWithoutMenu(profileId: String): Boolean = store.data.first()[ProfileKeys(profileId).startWithoutMenu] ?: false

    suspend fun setStartWithoutMenu(enabled: Boolean, profileId: String = activeProfile.activeId) {
        store.edit { it[ProfileKeys(profileId).startWithoutMenu] = enabled }
    }

    private companion object {
        val LIVE_POLL = intPreferencesKey("live_poll_seconds")
        val SECOND_DISPLAY = booleanPreferencesKey("use_second_display")
    }
}
