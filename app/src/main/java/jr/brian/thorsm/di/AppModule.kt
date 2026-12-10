package jr.brian.thorsm.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.settings.OnboardingPrefs
import jr.brian.thorsm.data.settings.OnboardingStore
import jr.brian.thorsm.data.settings.ProfileNamespaceMigration
import jr.brian.thorsm.data.status.ScriptStatusMonitor
import jr.brian.thorsm.data.status.ScriptStatusSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** Scope for work that outlives a screen (installs, status watches), shared by both activities. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

private const val DATASTORE_NAME = "thorsm"
// Before ThorSM held more than one script, the per-script keys had plain names; they belong to AynRamScript.
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = DATASTORE_NAME,
    produceMigrations = { listOf(ProfileNamespaceMigration(AynRamScriptProfile.id)) },
)
// The tour's seen flag, in a file of its own that backups leave out (res/xml/data_extraction_rules.xml).
private val Context.onboardingDataStore: DataStore<Preferences> by preferencesDataStore(name = OnboardingStore.FILE_NAME)

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @AppScope
    fun provideAppScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.dataStore

    @Provides
    @Singleton
    @OnboardingPrefs
    fun provideOnboardingDataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.onboardingDataStore

    @Provides
    fun provideScriptStatusSource(monitor: ScriptStatusMonitor): ScriptStatusSource = monitor
}
