package jr.brian.thorsm.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/** The onboarding DataStore, a file of its own so backups can leave it out (res/xml/data_extraction_rules.xml). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class OnboardingPrefs

/**
 * Onboarding state for the whole app, not per script: whether the tour was seen (finished or skipped). It lives in its
 * own DataStore file ([FILE_NAME]), which the backup rules exclude, so a restored or moved install shows the tour
 * again while every other setting still backs up as before.
 */
@Singleton
class OnboardingStore @Inject constructor(@param:OnboardingPrefs private val store: DataStore<Preferences>) {

    /** True once the tour was finished or skipped. */
    val tourSeen: Flow<Boolean> = store.data.map { it[TOUR_SEEN] ?: false }.distinctUntilChanged()

    suspend fun setTourSeen(seen: Boolean = true) {
        store.edit { it[TOUR_SEEN] = seen }
    }

    companion object {
        /** The DataStore name; the file is `datastore/onboarding.preferences_pb`, named in the backup rules. */
        const val FILE_NAME = "onboarding"
        private val TOUR_SEEN = booleanPreferencesKey("tour_seen")
    }
}
