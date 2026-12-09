package jr.brian.thorsm.data.games

import androidx.datastore.preferences.core.stringSetPreferencesKey
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SeenGamesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `seen keys are kept per profile and emulator, and add up`() {
        val file = tmp.root.resolve("thorsm.preferences_pb")
        TestDataStores.use(file) { store, _ ->
            val seen = SeenGames(store, "savescript")
            assertEquals(mapOf("ppsspp" to emptySet<String>()), seen.seen(listOf("ppsspp")))
            seen.markSeen("ppsspp", listOf("ULUS10041DATA00", "_shared"))
            seen.markSeen("ppsspp", listOf("NPUH10091"))
            seen.markSeen("eden", listOf("0100F2C0115B6000"))
            seen.markSeen("eden", emptyList())
            assertEquals(
                mapOf(
                    "ppsspp" to setOf("ULUS10041DATA00", "_shared", "NPUH10091"),
                    "eden" to setOf("0100F2C0115B6000"),
                    "dolphin" to emptySet(),
                ),
                seen.seen(listOf("ppsspp", "eden", "dolphin")),
            )
            // Another profile's are its own.
            assertEquals(emptySet<String>(), SeenGames(store, "otherscript").seen(listOf("ppsspp"))["ppsspp"])
            // Stored in the profile's namespace.
            assertEquals(setOf("0100F2C0115B6000"), store.data.first()[stringSetPreferencesKey("savescript/games_seen/eden")])
        }
        // And still there when the store opens again.
        TestDataStores.use(file) { store, _ ->
            assertEquals(setOf("0100F2C0115B6000"), SeenGames(store, "savescript").seen(listOf("eden"))["eden"])
        }
    }
}
