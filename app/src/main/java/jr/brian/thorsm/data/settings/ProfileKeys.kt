package jr.brian.thorsm.data.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * DataStore keys that belong to one script profile, stored as `<profile id>/<name>` in the app's one "thorsm" store.
 * App-wide settings (live poll, second display, the active profile) keep plain names.
 */
class ProfileKeys(val profileId: String) {
    val defaultPackage: Preferences.Key<String> = stringPreferencesKey(name(DEFAULT_PACKAGE))
    val releaseAlerts: Preferences.Key<Boolean> = booleanPreferencesKey(name(RELEASE_ALERTS))
    val releaseSeenUpTo: Preferences.Key<Long> = longPreferencesKey(name(RELEASE_SEEN_UP_TO))
    val runHistory: Preferences.Key<String> = stringPreferencesKey(name(RUN_HISTORY))

    private fun name(key: String): String = "$profileId$SEPARATOR$key"

    companion object {
        private const val SEPARATOR = "/"
        const val DEFAULT_PACKAGE = "default_package"
        const val RELEASE_ALERTS = "script_release_alerts"
        const val RELEASE_SEEN_UP_TO = "script_release_seen_up_to"
        const val RUN_HISTORY = "run_history"
    }
}

/**
 * Moves the per-script keys from before ThorSM held more than one script (`default_package`, `run_history`, ...) into
 * [profileId]'s namespace. A namespaced value that already exists wins, and the old key is removed either way, so
 * running it again changes nothing.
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
        listOf(oldDefaultPackage, oldReleaseAlerts, oldReleaseSeenUpTo, oldRunHistory).any { it in prefs }

    fun migrated(prefs: Preferences): Preferences = prefs.toMutablePreferences().apply {
        move(oldDefaultPackage, keys.defaultPackage)
        move(oldReleaseAlerts, keys.releaseAlerts)
        move(oldReleaseSeenUpTo, keys.releaseSeenUpTo)
        move(oldRunHistory, keys.runHistory)
    }.toPreferences()

    private fun <T> MutablePreferences.move(from: Preferences.Key<T>, to: Preferences.Key<T>) {
        val value = this[from] ?: return
        remove(from)
        if (to !in this) this[to] = value
    }
}
