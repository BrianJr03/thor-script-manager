package jr.brian.thorsm.data.profile

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import jr.brian.thorsm.di.AppScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** The script the screens show, kept in DataStore. An id no longer in the registry falls back to its default. */
@Singleton
class ActiveProfileStore @Inject constructor(
    private val store: DataStore<Preferences>,
    private val registry: ProfileRegistry,
    @param:AppScope scope: CoroutineScope,
) {
    // DataStore 1.2.1 bumps its version before a write lands, so a first read of `data` taken during a write can pair
    // the old value with the new version and then skip the write for good. select waits for that first read.
    private val firstRead = CompletableDeferred<Unit>()

    /** The selected profile. Starts at the registry's default until the stored choice is read. */
    val active: StateFlow<ScriptProfile> = store.data
        .map { prefs -> registry.get(prefs[KEY]) ?: registry.default }
        .onEach { firstRead.complete(Unit) }
        .onCompletion { firstRead.complete(Unit) }
        .stateIn(scope, SharingStarted.Eagerly, registry.default)

    val activeId: String get() = active.value.id

    /** Selects [id]. Returns false, changing nothing, when no profile has that id. */
    suspend fun select(id: String): Boolean {
        if (registry.get(id) == null) return false
        firstRead.await()
        store.edit { it[KEY] = id }
        return true
    }

    private companion object {
        val KEY = stringPreferencesKey("active_profile")
    }
}
