package jr.brian.thorsm.data

import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.data.settings.TestDataStores
import jr.brian.thorsm.domain.RunRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Two profiles side by side never share folders, settings, history or repositories. */
class TwoProfilesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val other = TestProfiles.OTHER
    private val registry = ProfileRegistry(listOf(AynRamScriptProfile, other))

    private fun storeFile(): File = tmp.root.resolve("thorsm.preferences_pb")

    @Test
    fun `install roots are separate folders under Download`() {
        val download = tmp.newFolder("Download")
        File(download, "AYNRAMSCRIPT").mkdirs()
        val ayn = VersionFolders(Dispatchers.IO, AynRamScriptProfile) { download }
        val second = VersionFolders(Dispatchers.IO, other) { download }
        assertEquals(File(download, "AYNRAMSCRIPT"), ayn.root)
        assertEquals(File(download, "OtherScript"), second.root)
        assertEquals("/sdcard/Download/AYNRAMSCRIPT/8.6-auto", ayn.shellPath("8.6-auto"))
        assertEquals("/sdcard/Download/AYNRAMSCRIPT", ayn.shellPath("AYNRAMSCRIPT"))
        assertEquals("/sdcard/Download/OtherScript/1.0-all", second.shellPath("1.0-all"))
        // The other profile has no manual-install folder, so AYNRAMSCRIPT is just an (unsafe-free) subfolder name there.
        assertEquals("/sdcard/Download/OtherScript/AYNRAMSCRIPT", second.shellPath("AYNRAMSCRIPT"))
    }

    @Test
    fun `scans find only each profile's own versions`() {
        val download = tmp.newFolder("Download")
        File(download, "AynRamScript/8.6-auto").apply { mkdirs() }.resolve("dropcache_ctl.sh").writeText("x")
        File(download, "OtherScript/1.0-all").apply { mkdirs() }.resolve("other_ctl.sh").writeText("x")
        // A folder of the wrong script in each root is ignored.
        File(download, "OtherScript/8.6-auto").apply { mkdirs() }.resolve("dropcache_ctl.sh").writeText("x")
        val ayn = VersionFolders(Dispatchers.IO, AynRamScriptProfile) { download }
        val second = VersionFolders(Dispatchers.IO, other) { download }
        TestDataStores.use(storeFile()) { _, _ ->
            assertEquals(listOf("8.6-auto"), ayn.scan().map { it.folderName })
            assertEquals(listOf("1.0-all"), second.scan().map { it.folderName })
        }
    }

    @Test
    fun `settings and history are kept per profile`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val active = ActiveProfileStore(store, registry, scope)
            val settings = SettingsStore(store, active)
            settings.setDefaultPackage(DefaultPackage.MATCH_RAM, AynRamScriptProfile.id)
            settings.setReleaseAlerts(true, other.id)
            settings.setLivePollSeconds(10)
            val aynSettings = settings.settingsFor(AynRamScriptProfile.id).first()
            val otherSettings = settings.settingsFor(other.id).first()
            assertEquals(DefaultPackage.MATCH_RAM, aynSettings.defaultPackage)
            assertFalse(aynSettings.releaseAlerts)
            assertEquals(DefaultPackage.AUTO, otherSettings.defaultPackage)
            assertTrue(otherSettings.releaseAlerts)
            assertEquals(10, aynSettings.livePollSeconds)
            assertEquals(10, otherSettings.livePollSeconds)

            val aynHistory = RunHistoryStore(store, AynRamScriptProfile)
            val otherHistory = RunHistoryStore(store, other)
            aynHistory.add(RunRecord("8.6-auto", AynRamScriptCommands.START_PLUS, 1, viaRoot = true))
            otherHistory.add(RunRecord("1.0-all", TestProfiles.OTHER_START, 2, viaRoot = true))
            otherHistory.add(RunRecord("1.0-all", TestProfiles.OTHER_STOP, 3, viaRoot = false))
            assertEquals(listOf("8.6-auto"), aynHistory.records.first().map { it.folderName })
            assertEquals(listOf(TestProfiles.OTHER_START, TestProfiles.OTHER_STOP), otherHistory.records.first().map { it.command })
        }
    }

    @Test
    fun `settings follow the active profile`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val active = ActiveProfileStore(store, registry, scope)
            val settings = SettingsStore(store, active)
            assertEquals(AynRamScriptProfile.id, active.activeId)
            settings.setDefaultPackage(DefaultPackage.MATCH_RAM)
            assertTrue(active.select(other.id))
            awaitActive(active, other)
            assertEquals(DefaultPackage.AUTO, settings.settings.first().defaultPackage)
            assertFalse(active.select("nope"))
            assertTrue(active.select(AynRamScriptProfile.id))
            awaitActive(active, AynRamScriptProfile)
            assertEquals(DefaultPackage.MATCH_RAM, settings.settings.first().defaultPackage)
        }
    }

    @Test
    fun `the active profile is remembered`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val active = ActiveProfileStore(store, registry, scope)
            active.select(other.id)
            awaitActive(active, other)
        }
        TestDataStores.use(storeFile()) { store, scope -> awaitActive(ActiveProfileStore(store, registry, scope), other) }
    }

    @Test
    fun `one instance per profile, made once`() {
        TestDataStores.use(storeFile()) { store, scope ->
            val active = ActiveProfileStore(store, registry, scope)
            val made = mutableListOf<String>()
            val perProfile = PerProfile(registry, active) { profile ->
                made += profile.id
                RunHistoryStore(store, profile)
            }
            val ayn = perProfile.get(AynRamScriptProfile.id)
            assertSame(ayn, perProfile.get(AynRamScriptProfile.id))
            assertSame(ayn, perProfile.active)
            val second = perProfile.get(other.id)
            assertNotSame(ayn, second)
            active.select(other.id)
            awaitActive(active, other)
            assertSame(second, perProfile.active)
            assertEquals(listOf(AynRamScriptProfile.id, other.id), made)
            assertTrue(runCatching { perProfile.get("nope") }.exceptionOrNull() is IllegalArgumentException)
        }
    }

    private suspend fun awaitActive(store: ActiveProfileStore, profile: ScriptProfile) {
        withTimeout(WAIT_MS) { store.active.first { it.id == profile.id } }
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
