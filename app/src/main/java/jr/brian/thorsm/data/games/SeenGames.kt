package jr.brian.thorsm.data.games

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import jr.brian.thorsm.data.settings.ProfileKeys
import kotlinx.coroutines.flow.first

/**
 * Which games ThorSM has shown, per emulator, so a game that turns up later can be marked new. A key stays seen once it
 * has been, even when its save goes away for a while. One per profile.
 */
class SeenGames(private val store: DataStore<Preferences>, profileId: String) {
    private val keys = ProfileKeys(profileId)

    /** The seen keys of each of [emulators] (empty for one never shown). */
    suspend fun seen(emulators: Collection<String>): Map<String, Set<String>> {
        val prefs = store.data.first()
        return emulators.associateWith { prefs[keys.gamesSeen(it)].orEmpty() }
    }

    /** Adds [gameKeys] to [emulator]'s seen keys. */
    suspend fun markSeen(emulator: String, gameKeys: Collection<String>) {
        if (gameKeys.isEmpty()) return
        val key = keys.gamesSeen(emulator)
        store.edit { prefs ->
            val seen = prefs[key].orEmpty()
            if (!seen.containsAll(gameKeys)) prefs[key] = seen + gameKeys
        }
    }
}
