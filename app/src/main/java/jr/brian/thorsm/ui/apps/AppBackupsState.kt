package jr.brian.thorsm.ui.apps

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.InstalledApp
import jr.brian.thorsm.data.progress.ProgressRun

/** Which apps the picker shows. */
enum class AppsFilter {
    ALL,
    BACKED_UP,
    NOT_BACKED_UP,
}

/** One app in the picker: what SaveScript listed, the name people know it by, and its newest backup. */
data class AppRow(
    val app: InstalledApp,
    /** The app's name, or its package name when ThorSM can't see it. */
    val label: String,
    val lastBackup: AppBackup? = null,
) {
    val packageName: String get() = app.packageName

    /** The label is a name, not the package name again. */
    val named: Boolean get() = label != packageName
}

/**
 * The confirmation before a backup of [row]. [skipGameFiles] is null for an app without game installs to leave out;
 * else whether they're left out (on by default). [freeBytes] is the free space where the backups go, null while it's
 * read or when it can't be told.
 */
data class AppConfirm(
    val row: AppRow,
    val skipGameFiles: Boolean?,
    val freeBytes: Long? = null,
) {
    /** About what the backup reads (the list doesn't have Android/data and obb, so it can be more). */
    val estimate: Long get() = row.app.backupEstimate

    /** The estimate and SaveScript's spare room don't fit in [freeBytes]. */
    val lowSpace: Boolean get() = freeBytes != null && estimate + SPARE_BYTES > freeBytes

    companion object {
        /** SaveScript wants this much left over after a backup. */
        const val SPARE_BYTES = 64L * 1024 * 1024
    }
}

/**
 * Whole app backups of one script as the screens show them: the card's summary, and while it is [open] the picker with
 * its filter and search, the confirmation, and the backup running in the background.
 */
data class AppBackupsUiState(
    /** The script can back up apps; without, there's no card and nothing opens. */
    val available: Boolean = false,
    val folder: String? = null,
    /** The version has the app commands; null until checked. False: an older version, it needs an update. */
    val supported: Boolean? = null,
    val open: Boolean = false,
    /** The list is being made or read. */
    val loading: Boolean = false,
    /** The folder has an app list; false before the first one is made. */
    val listed: Boolean = false,
    /** Why the list couldn't be made again; the last one still shows. */
    val error: UiText? = null,
    /** Every listed app, by name. */
    val apps: List<AppRow> = emptyList(),
    val filter: AppsFilter = AppsFilter.ALL,
    val query: String = "",
    /** The package of the focused row, for the bottom screen. */
    val focused: String? = null,
    val confirm: AppConfirm? = null,
    /** That the last backup didn't start, and why. */
    val startError: UiText? = null,
    /** The backup started last: running, or ended until dismissed. */
    val run: ProgressRun? = null,
    /** The script runs another command (a backup, a restore), so nothing starts now. */
    val busy: Boolean = false,
    /** A long run (a backup, restore, copy, export or import) goes on in the background, so no backup starts now. */
    val longRun: Boolean = false,
    /** The apps whose data holds game installs a backup can leave out. */
    val gameFilesApps: Set<String> = emptySet(),
    /** The pane is on screen (not another section). */
    val shown: Boolean = false,
) {
    val running: Boolean get() = run?.running == true

    /** A backup can start: a version that has the commands, nothing running, and the list not being made. */
    val canStart: Boolean get() = folder != null && supported == true && !running && !busy && !longRun && !loading

    /** The apps the filter and search let through, in [apps] order. */
    val visible: List<AppRow> get() = shownApps(apps, filter, query)

    val backedUp: Int get() = apps.count { it.lastBackup != null }

    fun count(filter: AppsFilter): Int = apps.count { it.passes(filter) }

    /**
     * The focused app among the [visible] ones. When the filter or search hides it, or nothing was focused yet, the
     * first visible app; null when none is visible.
     */
    val focusedRow: AppRow?
        get() {
            val shown = visible
            return shown.firstOrNull { it.packageName == focused } ?: shown.firstOrNull()
        }

    /** The app of the run, as the picker names it. */
    val runRow: AppRow? get() = run?.let { r -> apps.firstOrNull { it.packageName == r.shownSubject } }

    /** What the bottom screen shows while the pane is on screen; null otherwise. */
    fun panelState(): AppBackupsPanelState? =
        if (!open || !shown) null else AppBackupsPanelState(focusedRow, focusedRow?.packageName in gameFilesApps)
}

/**
 * What the bottom screen shows while the app backup picker is open: the focused app's details. A running backup shows
 * on the shared progress card above them.
 */
data class AppBackupsPanelState(
    val row: AppRow?,
    /** The focused app has game installs a backup can leave out. */
    val gameFiles: Boolean,
)

private fun AppRow.passes(filter: AppsFilter): Boolean = when (filter) {
    AppsFilter.ALL -> true
    AppsFilter.BACKED_UP -> lastBackup != null
    AppsFilter.NOT_BACKED_UP -> lastBackup == null
}

/** [apps] through [filter], then [query] against the name and package (any case, any order of words). */
fun shownApps(apps: List<AppRow>, filter: AppsFilter, query: String): List<AppRow> {
    val words = query.trim().lowercase().split(WHITESPACE).filter { it.isNotEmpty() }
    return apps.filter { row ->
        row.passes(filter) && words.all { word -> row.label.lowercase().contains(word) || row.packageName.lowercase().contains(word) }
    }
}

/**
 * The picker's rows: each listed app with its name ([labels], else its package) and its newest backup from [backups],
 * by name in any case, then by package.
 */
fun appRows(apps: List<InstalledApp>, labels: Map<String, String>, backups: List<AppBackup>): List<AppRow> {
    val newest = backups.groupBy { it.packageName }.mapValues { (_, list) -> list.maxWith(compareBy<AppBackup> { it.time }.thenBy { it.id }) }
    return apps.map { AppRow(it, labels[it.packageName]?.takeIf(String::isNotBlank) ?: it.packageName, newest[it.packageName]) }
        .sortedWith(compareBy<AppRow, String>(String.CASE_INSENSITIVE_ORDER) { it.label }.thenBy { it.packageName })
}

private val WHITESPACE = Regex("""\s+""")
