package jr.brian.thorsm.data.alerts

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.settings.ProfileKeys
import kotlinx.coroutines.flow.first
import java.time.Instant

/**
 * Which of a profile's releases are no longer new: everything published up to the newest one seen in Versions or
 * alerted. One per profile.
 */
class SeenReleases(private val store: DataStore<Preferences>, profileId: String) {
    private val seenUpToKey = ProfileKeys(profileId).releaseSeenUpTo

    /** Publish time of the newest release seen, or null before the first list was ever loaded. */
    suspend fun seenUpTo(): Instant? = store.data.first()[seenUpToKey]?.let(Instant::ofEpochMilli)

    suspend fun markSeen(releases: List<Release>) {
        val newest = releases.mapNotNull { it.publishedAt }.maxOrNull() ?: return
        store.edit { prefs ->
            if (newest.toEpochMilli() > (prefs[seenUpToKey] ?: Long.MIN_VALUE)) prefs[seenUpToKey] = newest.toEpochMilli()
        }
    }
}

/** The releases in [releases] published after [seenUpTo], newest first. Nothing is new before a first list was seen. */
fun newReleases(releases: List<Release>, seenUpTo: Instant?): List<Release> {
    if (seenUpTo == null) return emptyList()
    return releases.filter { it.publishedAt?.isAfter(seenUpTo) == true }.sortedByDescending { it.publishedAt }
}
