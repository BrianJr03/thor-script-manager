package jr.brian.thorsm.data.settings

import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The tour's seen flag: off on a fresh install, kept once set, in its own file (the one the backup rules name). */
class OnboardingStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `a fresh install hasn't seen the tour`() {
        val file = tmp.newFolder().resolve(FILE)
        TestDataStores.use(file) { store, _ -> assertFalse(OnboardingStore(store).tourSeen.first()) }
    }

    @Test
    fun `seen is kept across launches`() {
        val file = tmp.newFolder().resolve(FILE)
        TestDataStores.use(file) { store, _ -> OnboardingStore(store).setTourSeen() }
        TestDataStores.use(file) { store, _ -> assertTrue(OnboardingStore(store).tourSeen.first()) }
    }

    @Test
    fun `it can be cleared again`() {
        val file = tmp.newFolder().resolve(FILE)
        TestDataStores.use(file) { store, _ ->
            val onboarding = OnboardingStore(store)
            onboarding.setTourSeen()
            onboarding.setTourSeen(false)
            assertFalse(onboarding.tourSeen.first())
        }
    }

    @Test
    fun `the file name matches the backup rules`() {
        assertEquals("onboarding", OnboardingStore.FILE_NAME)
    }

    private companion object {
        const val FILE = "onboarding.preferences_pb"
    }
}
