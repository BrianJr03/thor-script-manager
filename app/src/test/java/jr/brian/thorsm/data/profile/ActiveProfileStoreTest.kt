package jr.brian.thorsm.data.profile

import androidx.datastore.core.FileStorage
import androidx.datastore.core.Serializer
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesFileSerializer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import kotlin.coroutines.CoroutineContext

/** [ActiveProfileStore.select] always shows up in [ActiveProfileStore.active], even when the store's first read is late. */
class ActiveProfileStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val registry = ProfileRegistry(ProfileRegistry.BUILT_IN)
    private val ayn = AynRamScriptProfile

    /** Writes slowly and says when a write has started, to hold DataStore's write window open. */
    private class SlowWrites : Serializer<Preferences> by PreferencesFileSerializer {
        val writing = CompletableDeferred<Unit>()

        override suspend fun writeTo(t: Preferences, output: OutputStream) {
            writing.complete(Unit)
            delay(WRITE_MS)
            PreferencesFileSerializer.writeTo(t, output)
        }

        override suspend fun readFrom(input: InputStream): Preferences = PreferencesFileSerializer.readFrom(input)
    }

    /** Runs nothing until [gate] opens, so the store's collector can be made to start late. */
    private class GatedDispatcher(private val gate: CountDownLatch) : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            Dispatchers.IO.dispatch(context, Runnable {
                gate.await()
                block.run()
            })
        }
    }

    @Test
    fun `a choice made while the stored one is still loading shows up`() {
        val serializer = SlowWrites()
        val dataScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val gate = CountDownLatch(1)
        val activeScope = CoroutineScope(GatedDispatcher(gate) + SupervisorJob())
        try {
            val store = PreferenceDataStoreFactory.create(
                storage = FileStorage(serializer) { tmp.root.resolve("thorsm.preferences_pb") },
                scope = dataScope,
            )
            val active = ActiveProfileStore(store, registry, activeScope)
            runBlocking {
                val selecting = async(Dispatchers.IO) { active.select(ayn.id) }
                // The collector starts during the write if select lets the write start first.
                withTimeoutOrNull(WRITE_MS / 2) { serializer.writing.await() }
                gate.countDown()
                assertTrue(withTimeout(WAIT_MS) { selecting.await() })
                assertEquals(ayn.id, withTimeout(WAIT_MS) { active.active.first { it.id == ayn.id } }.id)
            }
        } finally {
            gate.countDown()
            runBlocking {
                activeScope.coroutineContext[Job]?.cancelAndJoin()
                dataScope.coroutineContext[Job]?.cancelAndJoin()
            }
        }
    }

    @Test
    fun `an unknown id changes nothing`() {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { tmp.root.resolve("thorsm.preferences_pb") }
            val active = ActiveProfileStore(store, registry, scope)
            runBlocking { assertFalse(active.select("nope")) }
            assertEquals(registry.default.id, active.activeId)
        } finally {
            runBlocking { scope.coroutineContext[Job]?.cancelAndJoin() }
        }
    }

    private companion object {
        const val WRITE_MS = 500L
        const val WAIT_MS = 5_000L
    }
}
