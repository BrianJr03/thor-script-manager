package jr.brian.thorsm.data.apps

import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** An app the script can watch: its package name and the name people know it by. */
data class AppEntry(val packageName: String, val label: String)

/**
 * Looks up app names. Only apps with a launcher icon are visible to ThorSM (see `<queries>` in the manifest); others
 * keep their package name as the label.
 */
@Singleton
class AppLabels @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun entries(packages: List<String>): List<AppEntry> = withContext(io) {
        val pm = context.packageManager
        packages.map { pkg ->
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))).toString()
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg
            AppEntry(pkg, label)
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }
}
