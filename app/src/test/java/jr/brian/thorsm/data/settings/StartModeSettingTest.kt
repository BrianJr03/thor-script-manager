package jr.brian.thorsm.data.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.SaveScriptProfile
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Settings' Start mode: Plus until changed, kept per script as `<profile>/start_mode`. */
class StartModeSettingTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val registry = ProfileRegistry(ProfileRegistry.BUILT_IN)
    private val ayn = AynRamScriptProfile.id
    private val save = SaveScriptProfile.id

    private fun storeFile() = tmp.root.resolve("thorsm.preferences_pb")

    @Test
    fun `Plus is the default`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val settings = SettingsStore(store, ActiveProfileStore(store, registry, scope))
            assertEquals(StartMode.PLUS, settings.startMode(ayn).first())
            assertEquals(StartMode.PLUS, settings.settingsFor(ayn).first().startMode)
        }
    }

    @Test
    fun `the choice round trips per script under the profile's own key`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val settings = SettingsStore(store, ActiveProfileStore(store, registry, scope))
            settings.setStartMode(StartMode.BASIC, ayn)
            assertEquals(StartMode.BASIC, settings.startMode(ayn).first())
            assertEquals(StartMode.BASIC, settings.settingsFor(ayn).first().startMode)
            assertEquals(StartMode.PLUS, settings.startMode(save).first())
            assertEquals("BASIC", store.data.first()[stringPreferencesKey("aynramscript/start_mode")])

            settings.setStartMode(StartMode.PLUS, ayn)
            assertEquals(StartMode.PLUS, settings.startMode(ayn).first())
        }
    }

    @Test
    fun `Start without the menu is off until turned on, per script`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val settings = SettingsStore(store, ActiveProfileStore(store, registry, scope))
            assertEquals(false, settings.startWithoutMenu(ayn))
            assertEquals(false, settings.settingsFor(ayn).first().startWithoutMenu)

            settings.setStartWithoutMenu(true, ayn)
            assertEquals(true, settings.startWithoutMenu(ayn))
            assertEquals(true, settings.settingsFor(ayn).first().startWithoutMenu)
            assertEquals(false, settings.startWithoutMenu(save))
            assertEquals(true, store.data.first()[booleanPreferencesKey("aynramscript/start_without_menu")])

            settings.setStartWithoutMenu(false, ayn)
            assertEquals(false, settings.startWithoutMenu(ayn))
        }
    }

    @Test
    fun `an unknown stored value reads as Plus`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val settings = SettingsStore(store, ActiveProfileStore(store, registry, scope))
            store.updateData { prefs ->
                prefs.toMutablePreferences().apply { this[stringPreferencesKey("aynramscript/start_mode")] = "TURBO" }
            }
            assertEquals(StartMode.PLUS, settings.startMode(ayn).first())
        }
    }
}
