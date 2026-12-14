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

/** An app installed here: its [label] (null when it has no name of its own) and its [versionName], when it has one. */
data class InstalledAppInfo(val label: String?, val versionName: String?)

/**
 * Looks up app names. Every installed app is visible to ThorSM (QUERY_ALL_PACKAGES in the manifest, for the app backup
 * picker); one that still can't be seen keeps its package name as the label.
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

    /** Like [entries], keeping only the apps installed here (and visible to ThorSM), in the order given. */
    suspend fun installed(packages: List<String>): List<AppEntry> = withContext(io) {
        val pm = context.packageManager
        packages.mapNotNull { pkg ->
            runCatching { pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0)) }.getOrNull()?.let { info ->
                AppEntry(pkg, pm.getApplicationLabel(info).toString().ifBlank { pkg })
            }
        }
    }

    /**
     * The [packages] installed here (and visible to ThorSM), by package: each one's name (null when it has none of its
     * own) and version name.
     */
    suspend fun installedApps(packages: Collection<String>): Map<String, InstalledAppInfo> = withContext(io) {
        val pm = context.packageManager
        packages.mapNotNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)) }.getOrNull()?.let { info ->
                val label = info.applicationInfo?.let { pm.getApplicationLabel(it).toString() }?.takeIf { it.isNotBlank() && it != pkg }
                pkg to InstalledAppInfo(label, info.versionName?.takeIf { it.isNotBlank() })
            }
        }.toMap()
    }

    /** App names for the [packages] installed here (and visible to ThorSM). Others, and blank names, are left out. */
    suspend fun names(packages: Collection<String>): Map<String, String> =
        installed(packages.toList()).filter { it.label != it.packageName }.associate { it.packageName to it.label }
}
