package jr.brian.thorsm.data.alerts

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import jr.brian.thorsm.data.github.Release
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Which AynRamScript releases are no longer new: everything published up to the newest one seen in Versions or alerted. */
@Singleton
class SeenReleases @Inject constructor(private val store: DataStore<Preferences>) {

    /** Publish time of the newest release seen, or null before the first list was ever loaded. */
    suspend fun seenUpTo(): Instant? = store.data.first()[SEEN_UP_TO]?.let(Instant::ofEpochMilli)

    suspend fun markSeen(releases: List<Release>) {
        val newest = releases.mapNotNull { it.publishedAt }.maxOrNull() ?: return
        store.edit { prefs ->
            if (newest.toEpochMilli() > (prefs[SEEN_UP_TO] ?: Long.MIN_VALUE)) prefs[SEEN_UP_TO] = newest.toEpochMilli()
        }
    }

    private companion object {
        val SEEN_UP_TO = longPreferencesKey("script_release_seen_up_to")
    }
}

/** The releases in [releases] published after [seenUpTo], newest first. Nothing is new before a first list was seen. */
fun newReleases(releases: List<Release>, seenUpTo: Instant?): List<Release> {
    if (seenUpTo == null) return emptyList()
    return releases.filter { it.publishedAt?.isAfter(seenUpTo) == true }.sortedByDescending { it.publishedAt }
}
