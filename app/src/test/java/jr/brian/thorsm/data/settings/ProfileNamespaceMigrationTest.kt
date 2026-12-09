package jr.brian.thorsm.data.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import jr.brian.thorsm.data.history.RunHistoryCodec
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.domain.RunRecord
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProfileNamespaceMigrationTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val migration = ProfileNamespaceMigration("aynramscript")
    private val keys = ProfileKeys("aynramscript")

    private val oldPackage = stringPreferencesKey("default_package")
    private val oldAlerts = booleanPreferencesKey("script_release_alerts")
    private val oldSeen = longPreferencesKey("script_release_seen_up_to")
    private val oldHistory = stringPreferencesKey("run_history")
    private val livePoll = intPreferencesKey("live_poll_seconds")
    private val secondDisplay = booleanPreferencesKey("use_second_display")

    private val history = listOf(
        RunRecord("8.6-auto", AynRamScriptCommands.START_PLUS, 1_765_000_000_000, viaRoot = true),
        RunRecord("8.6-auto", AynRamScriptCommands.REPORT, 1_765_000_100_000, viaRoot = false),
        RunRecord("8.5-auto", AynRamScriptCommands.STOP, 1_765_000_200_000, viaRoot = true),
    )

    private val oldStore = preferencesOf(
        oldPackage to "MATCH_RAM",
        oldAlerts to true,
        oldSeen to 1_765_000_000_000,
        oldHistory to RunHistoryCodec.encode(history),
        livePoll to 5,
        secondDisplay to false,
    )

    @Test
    fun `copies the per-script keys and leaves app-wide ones`() {
        assertTrue(migration.needsMigration(oldStore))
        val out = migration.migrated(oldStore)
        assertEquals("MATCH_RAM", out[keys.defaultPackage])
        assertEquals(true, out[keys.releaseAlerts])
        assertEquals(1_765_000_000_000, out[keys.releaseSeenUpTo])
        assertEquals(5, out[livePoll])
        assertEquals(false, out[secondDisplay])
        assertEquals(true, out[keys.migrated])
        assertEquals(
            setOf(
                "default_package", "script_release_alerts", "script_release_seen_up_to", "run_history",
                "aynramscript/default_package", "aynramscript/script_release_alerts", "aynramscript/script_release_seen_up_to",
                "aynramscript/run_history", "aynramscript/migrated_plain_keys", "live_poll_seconds", "use_second_display",
            ),
            out.asMap().keys.map { it.name }.toSet(),
        )
    }

    @Test
    fun `old keys keep their values for a downgrade`() {
        val out = migration.migrated(oldStore)
        listOf(oldPackage, oldAlerts, oldSeen, oldHistory).forEach { assertEquals(it.name, oldStore[it], out[it]) }
    }

    @Test
    fun `a later change in the namespace is never overwritten by the old keys`() {
        val once = migration.migrated(oldStore).toMutablePreferences().apply {
            this[keys.defaultPackage] = "AUTO"
            remove(keys.runHistory)
        }.toPreferences()
        assertFalse(migration.needsMigration(once))
        val again = migration.migrated(once)
        assertEquals("AUTO", again[keys.defaultPackage])
        assertFalse(keys.runHistory in again)
    }

    @Test
    fun `history decodes the same after migration`() {
        val out = migration.migrated(oldStore)
        assertEquals(history, RunHistoryCodec.decode(out[keys.runHistory].orEmpty()))
    }

    @Test
    fun `running it twice changes nothing`() {
        val once = migration.migrated(oldStore)
        assertFalse(migration.needsMigration(once))
        assertEquals(once, migration.migrated(once))
    }

    @Test
    fun `an empty store needs nothing and stays empty`() {
        assertFalse(migration.needsMigration(emptyPreferences()))
        assertEquals(emptyPreferences(), migration.migrated(emptyPreferences()))
    }

    @Test
    fun `a value already in the namespace wins over a leftover old key`() {
        val mixed = preferencesOf(oldPackage to "MATCH_RAM", keys.defaultPackage to "AUTO")
        val out = migration.migrated(mixed)
        assertEquals("AUTO", out[keys.defaultPackage])
        assertEquals("MATCH_RAM", out[oldPackage])
    }

    @Test
    fun `an old store file opens migrated, and reopening it keeps it`() {
        val file = tmp.root.resolve("thorsm.preferences_pb")
        TestDataStores.use(file) { store, _ ->
            store.edit { prefs ->
                prefs[oldPackage] = "MATCH_RAM"
                prefs[oldAlerts] = true
                prefs[oldSeen] = 1_765_000_000_000
                prefs[oldHistory] = RunHistoryCodec.encode(history)
                prefs[livePoll] = 5
                prefs[secondDisplay] = false
            }
        }
        val first = TestDataStores.use(file, listOf(migration)) { store, _ -> store.data.first() }
        assertEquals(migration.migrated(oldStore), first)
        val second = TestDataStores.use(file, listOf(ProfileNamespaceMigration("aynramscript"))) { store, _ -> store.data.first() }
        assertEquals(first, second)
        assertEquals(history, RunHistoryCodec.decode(second[keys.runHistory].orEmpty()))
    }
}
