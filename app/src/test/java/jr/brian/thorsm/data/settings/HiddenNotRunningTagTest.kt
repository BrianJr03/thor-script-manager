package jr.brian.thorsm.data.settings

import androidx.datastore.preferences.core.stringPreferencesKey
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.SaveScriptProfile
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Hide on the "isn't running yet" notice: remembered per script, as `<profile>/hide_not_running_tag`. */
class HiddenNotRunningTagTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val registry = ProfileRegistry(ProfileRegistry.BUILT_IN)
    private val ayn = AynRamScriptProfile.id
    private val save = SaveScriptProfile.id

    private fun storeFile() = tmp.root.resolve("thorsm.preferences_pb")

    @Test
    fun `nothing is hidden at first`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val settings = SettingsStore(store, ActiveProfileStore(store, registry, scope))
            assertNull(settings.hiddenNotRunningTag(ayn).first())
            assertNull(settings.hiddenNotRunningTag(save).first())
        }
    }

    @Test
    fun `hiding is per script, under the profile's own key, and the last hide wins`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val settings = SettingsStore(store, ActiveProfileStore(store, registry, scope))
            settings.hideNotRunning(ayn, "8.6")
            assertEquals("8.6", settings.hiddenNotRunningTag(ayn).first())
            assertNull(settings.hiddenNotRunningTag(save).first())
            assertEquals("8.6", store.data.first()[stringPreferencesKey("aynramscript/hide_not_running_tag")])

            settings.hideNotRunning(save, "v0.1.2")
            settings.hideNotRunning(ayn, "8.7")
            assertEquals("8.7", settings.hiddenNotRunningTag(ayn).first())
            assertEquals("v0.1.2", settings.hiddenNotRunningTag(save).first())
        }
    }

    @Test
    fun `a hidden tag is remembered across restarts`() {
        TestDataStores.use(storeFile()) { store, scope ->
            SettingsStore(store, ActiveProfileStore(store, registry, scope)).hideNotRunning(save, "v0.1.2")
        }
        TestDataStores.use(storeFile()) { store, scope ->
            assertEquals("v0.1.2", SettingsStore(store, ActiveProfileStore(store, registry, scope)).hiddenNotRunningTag(save).first())
        }
    }
}
