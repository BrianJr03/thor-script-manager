package jr.brian.thorsm.data.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey

/**
 * DataStore keys that belong to one script profile, stored as `<profile id>/<name>` in the app's one "thorsm" store.
 * App-wide settings (live poll, second display, the active profile) keep plain names.
 */
class ProfileKeys(val profileId: String) {
    val defaultPackage: Preferences.Key<String> = stringPreferencesKey(name(DEFAULT_PACKAGE))
    val releaseAlerts: Preferences.Key<Boolean> = booleanPreferencesKey(name(RELEASE_ALERTS))

    /** The tag whose "isn't running yet" notice the user hid; a newer version brings it back. */
    val hideNotRunningTag: Preferences.Key<String> = stringPreferencesKey(name(HIDE_NOT_RUNNING_TAG))

    val releaseSeenUpTo: Preferences.Key<Long> = longPreferencesKey(name(RELEASE_SEEN_UP_TO))
    val runHistory: Preferences.Key<String> = stringPreferencesKey(name(RUN_HISTORY))

    /** How long each command's last few runs took, for the "about how long" estimate (CommandTimingStore). */
    val commandTimes: Preferences.Key<String> = stringPreferencesKey(name(COMMAND_TIMES))
    val restartIfStopped: Preferences.Key<Boolean> = booleanPreferencesKey(name(RESTART_IF_STOPPED))

    /** The mode Start runs in, for a script with more than one ([StartMode]'s name). */
    val startMode: Preferences.Key<String> = stringPreferencesKey(name(START_MODE))

    /** Start skips the script's own window (menu), in versions that can. */
    val startWithoutMenu: Preferences.Key<Boolean> = booleanPreferencesKey(name(START_WITHOUT_MENU))

    /** The keys of [emulator]'s games that ThorSM has shown, so the ones it hasn't can be marked new. */
    fun gamesSeen(emulator: String): Preferences.Key<Set<String>> = stringSetPreferencesKey(name("$GAMES_SEEN$SEPARATOR$emulator"))

    /** Set once the keys from before multiple scripts were copied into this namespace. */
    val migrated: Preferences.Key<Boolean> = booleanPreferencesKey(name(MIGRATED))

    private fun name(key: String): String = "$profileId$SEPARATOR$key"

    companion object {
        private const val SEPARATOR = "/"
        const val DEFAULT_PACKAGE = "default_package"
        const val RELEASE_ALERTS = "script_release_alerts"
        const val HIDE_NOT_RUNNING_TAG = "hide_not_running_tag"
        const val RELEASE_SEEN_UP_TO = "script_release_seen_up_to"
        const val RUN_HISTORY = "run_history"
        const val COMMAND_TIMES = "command_times"
        const val RESTART_IF_STOPPED = "restart_if_stopped"
        const val START_MODE = "start_mode"
        const val START_WITHOUT_MENU = "start_without_menu"
        const val GAMES_SEEN = "games_seen"
        private const val MIGRATED = "migrated_plain_keys"
    }
}

/**
 * Copies the per-script keys from before ThorSM held more than one script (`default_package`, `run_history`, ...) into
 * [profileId]'s namespace. The old keys stay, so a downgrade to a version that only knows them still finds the user's
 * settings and history. A namespaced value that already exists wins, and a marker key makes it run once only.
 */
class ProfileNamespaceMigration(private val profileId: String) : DataMigration<Preferences> {
    private val keys = ProfileKeys(profileId)
    private val oldDefaultPackage = stringPreferencesKey(ProfileKeys.DEFAULT_PACKAGE)
    private val oldReleaseAlerts = booleanPreferencesKey(ProfileKeys.RELEASE_ALERTS)
    private val oldReleaseSeenUpTo = longPreferencesKey(ProfileKeys.RELEASE_SEEN_UP_TO)
    private val oldRunHistory = stringPreferencesKey(ProfileKeys.RUN_HISTORY)

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = needsMigration(currentData)

    override suspend fun migrate(currentData: Preferences): Preferences = migrated(currentData)

    override suspend fun cleanUp() = Unit

    fun needsMigration(prefs: Preferences): Boolean =
        keys.migrated !in prefs && listOf(oldDefaultPackage, oldReleaseAlerts, oldReleaseSeenUpTo, oldRunHistory).any { it in prefs }

    fun migrated(prefs: Preferences): Preferences {
        if (!needsMigration(prefs)) return prefs
        return prefs.toMutablePreferences().apply {
            copy(oldDefaultPackage, keys.defaultPackage)
            copy(oldReleaseAlerts, keys.releaseAlerts)
            copy(oldReleaseSeenUpTo, keys.releaseSeenUpTo)
            copy(oldRunHistory, keys.runHistory)
            this[keys.migrated] = true
        }.toPreferences()
    }

    private fun <T> MutablePreferences.copy(from: Preferences.Key<T>, to: Preferences.Key<T>) {
        val value = this[from] ?: return
        if (to !in this) this[to] = value
    }
}
