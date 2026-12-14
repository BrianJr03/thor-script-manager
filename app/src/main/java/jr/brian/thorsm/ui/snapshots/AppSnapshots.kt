package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.InstalledAppInfo

/**
 * An app with whole app backups, in the snapshot browser: its name when it's installed here (null: show the package),
 * the version installed now, and its backups newest first. An app that isn't installed anymore keeps its backups.
 */
data class SnapshotApp(
    val packageName: String,
    val backups: List<AppBackup>,
    /** Installed here now. */
    val installed: Boolean = false,
    /** Its own name, when it's installed and has one. */
    val label: String? = null,
    /** The version installed now; null when it isn't installed or has no version name. */
    val installedVersion: String? = null,
) {
    /** The name to show: the app's own, else its package. */
    val name: String get() = label ?: packageName
    val named: Boolean get() = label != null
    val newest: AppBackup? get() = backups.firstOrNull()
    val oldest: AppBackup? get() = backups.lastOrNull()
    val bytes: Long get() = backups.sumOf { it.bytes.coerceAtLeast(0L) }

    fun backup(id: String?): AppBackup? = backups.firstOrNull { it.id == id }

    /** [backup] holds another version than the one installed now (both known). */
    fun versionDiffers(backup: AppBackup): Boolean =
        installed && installedVersion != null && backup.versionName != null && installedVersion != backup.versionName

    companion object {
        /**
         * Every backed-up app in [backups], named from [installed] (the apps installed here, by package), A to Z by name
         * (then package), each with its backups newest first (by time, then id).
         */
        fun of(backups: List<AppBackup>, installed: Map<String, InstalledAppInfo>): List<SnapshotApp> =
            backups.groupBy { it.packageName }.map { (pkg, list) ->
                val info = installed[pkg]
                SnapshotApp(pkg, list.sortedWith(NEWEST_FIRST), installed = info != null, label = info?.label, installedVersion = info?.versionName)
            }.sortedWith(compareBy<SnapshotApp, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.packageName })

        private val NEWEST_FIRST: Comparator<AppBackup> = compareByDescending<AppBackup> { it.time }.thenByDescending { it.id }
    }
}

/**
 * What the browser knows about app backups for a version folder, apart from the list: whether the version has them,
 * how many it keeps per app, and the backed-up apps installed here now.
 */
data class AppsInfo(
    val supported: Boolean = true,
    /** Backups kept per app; null when that can't be told. */
    val keep: Int? = null,
    val installed: Map<String, InstalledAppInfo> = emptyMap(),
)

/** [SnapshotsBrowser.focusBack] for an app's row, once its backups close; package names never hold a NUL. */
fun appFocusKey(packageName: String): String = "$APP_FOCUS_PREFIX$packageName"

private const val APP_FOCUS_PREFIX = "\u0000app:"

/** [packageName]'s backups, when it has any; the emulator selection closes. */
fun SnapshotsBrowser.selectingApp(packageName: String): SnapshotsBrowser =
    if (app(packageName) == null) {
        this
    } else {
        copy(selectedApp = packageName, focusedApp = packageName, focusedEmulator = null, focusedAppBackup = null, selected = null, focused = null, focusBack = null)
    }

/** Opens the app restore confirmation for [id], one of the selected app's backups. */
fun SnapshotsBrowser.askingAppRestore(id: String): SnapshotsBrowser =
    if (app(selectedApp)?.backup(id) == null) this else copy(confirmApp = id, focusedAppBackup = id)

/** A new list or app info: the app selection, focus and confirmation stay while what they point at is still there. */
internal fun SnapshotsBrowser.keepingApps(previous: SnapshotsBrowser): SnapshotsBrowser {
    val app = app(selectedApp)
    return copy(
        selectedApp = app?.packageName,
        focusedAppBackup = focusedAppBackup?.takeIf { app?.backup(it) != null },
        confirmApp = confirmApp?.takeIf { app?.backup(it) != null },
        focusBack = if (app == null && previous.selectedApp != null) appFocusKey(previous.selectedApp) else focusBack,
    )
}
