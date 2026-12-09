package jr.brian.thorsm.data.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * Real preferences DataStores on files in a test's temp folder. Each [open] gets its own scope; [use] closes it so the
 * same file can be opened again (DataStore allows one active instance per file).
 */
object TestDataStores {
    fun <T> use(
        file: File,
        migrations: List<DataMigration<Preferences>> = emptyList(),
        block: suspend (DataStore<Preferences>, CoroutineScope) -> T,
    ): T {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        return try {
            val store = PreferenceDataStoreFactory.create(migrations = migrations, scope = scope) { file }
            runBlocking { block(store, scope) }
        } finally {
            scope.cancel()
            // Let the cancelled store let go of the file before the next open.
            Thread.sleep(CLOSE_WAIT_MS)
        }
    }

    private const val CLOSE_WAIT_MS = 100L
}
