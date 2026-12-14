package jr.brian.thorsm.data.apps

import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.games.SkippedLine
import jr.brian.thorsm.data.profile.AppBackupsSpec

/** A flag SaveScript puts on an app in savescript_apps.txt or on an app backup in the snapshots list. */
enum class AppFlag(val word: String) {
    /** ThorSM itself: listed, never backed up or restored. */
    THORSM("thorsm"),

    /** The app shares its user id with other apps, so it can't be backed up on its own. */
    SHARED_UID("shared_uid"),

    /** Installed from more than one APK. */
    SPLIT("split"),
    DEBUGGABLE("debuggable");

    companion object {
        fun of(word: String): AppFlag? = entries.firstOrNull { it.word == word }

        /** A comma separated list, or `-` for none. Words this version doesn't know are left out. */
        fun parse(text: String): Set<AppFlag> =
            if (text == AppNames.NONE) emptySet() else text.split(',').mapNotNullTo(mutableSetOf()) { of(it.trim()) }
    }
}

/** Why an app can't be backed up; an app without one can. */
enum class AppBlock {
    THORSM,
    SHARED_UID,
}

/**
 * One app from savescript_apps.txt (a user app, from `pm list packages -3`). A value SaveScript couldn't read is null.
 * [dataBytes] includes the cache ([cacheBytes]), and both come from the system's last storage count, which can be a
 * day old.
 */
data class InstalledApp(
    val packageName: String,
    val uid: Int? = null,
    val versionCode: Long? = null,
    val versionName: String? = null,
    /** The app that installed it (`com.android.vending` for Play); null when unknown or installed by hand. */
    val installer: String? = null,
    val apkBytes: Long? = null,
    val dataBytes: Long? = null,
    val cacheBytes: Long? = null,
    val flags: Set<AppFlag> = emptySet(),
) {
    /** Why it can't be backed up; null when it can. */
    val block: AppBlock?
        get() = when {
            AppFlag.THORSM in flags -> AppBlock.THORSM
            AppFlag.SHARED_UID in flags -> AppBlock.SHARED_UID
            else -> null
        }

    val canBackUp: Boolean get() = block == null

    /** Its size as the list shows it: the APK files and the data (cache included). */
    val bytes: Long get() = (apkBytes ?: 0L) + (dataBytes ?: 0L)

    /**
     * About what a backup reads: the APK files and the data without the cache, which SaveScript leaves out. Android/data
     * and obb aren't in the list, so a backup can read more.
     */
    val backupEstimate: Long get() = (apkBytes ?: 0L) + ((dataBytes ?: 0L) - (cacheBytes ?: 0L)).coerceAtLeast(0L)
}

/** savescript_apps.txt as read: when SaveScript wrote it, with which version, the apps by package, and skipped lines. */
data class AppList(
    /** Seconds since 1970. */
    val time: Long,
    val version: String,
    val apps: List<InstalledApp>,
    val skipped: List<SkippedLine> = emptyList(),
)

/** Package names as SaveScript checks them (`app_valid_pkg`) and the `-` it writes for an unknown value. */
object AppNames {
    const val NONE = "-"
    private const val MAX_LENGTH = 255
    private val PACKAGE = Regex("""[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)*""")

    /** Letters, digits, `_` and `.`, not starting or ending with `.` and no `..`: safe in a request file and a path. */
    fun isValidPackage(name: String): Boolean = name.length <= MAX_LENGTH && PACKAGE.matches(name)

    private val BACKUP_ID = Regex("""\d{4}-\d{2}-\d{2}_\d{6}""")

    /** An app backup's id as SaveScript makes and checks it (`app_id_ok`): `YYYY-MM-DD_HHMMSS`. */
    fun isValidBackupId(id: String): Boolean = BACKUP_ID.matches(id)
}

/** How many backups SaveScript keeps per app ([AppBackupsSpec.keepKey]). */
object AppKeep {
    private val WHOLE_NUMBER = Regex("""\d{1,9}""")

    /**
     * The count in [conf] the way SaveScript's `conf_int` and `app_prune` read it: a whole number, at least 1 (0 keeps
     * one); [AppBackupsSpec.defaultKeep] without a valid line or settings file.
     */
    fun of(conf: String?, spec: AppBackupsSpec): Int {
        val value = conf?.let { ConfEditor.value(it, spec.keepKey) }?.trim()
        return value?.takeIf { WHOLE_NUMBER.matches(it) }?.toInt()?.coerceAtLeast(1) ?: spec.defaultKeep
    }

    /** [conf] keeping [count] backups per app; only that line is rewritten. Fails on a count under 1. */
    fun with(conf: String, spec: AppBackupsSpec, count: Int): String {
        require(count >= 1) { "app backups to keep must be at least 1, was $count" }
        return ConfEditor.withValue(conf, spec.keepKey, count.toString())
    }
}

/**
 * Reads savescript_apps.txt (savescript_apps.sh in save-script): tab separated, `APPS <time> <version>` first, then one
 * `APP <package> <uid> <versionCode> <versionName> <installer> <apk bytes> <data bytes> <cache bytes> <flags>` line per
 * app. The file is on shared storage, so nothing in it is trusted: packages must be valid, numbers whole, and a version
 * name loses control characters. Fields added at the end of a line are ignored, as are unknown records. Lines that don't
 * fit, a second line for the same package, and lines past [MAX_APPS] are skipped. Null without an `APPS` line.
 */
object AppListParser {
    /** More user apps than a handheld has; the rest of a longer file is skipped. */
    const val MAX_APPS = 5_000

    private const val APPS = "APPS"
    private const val APP = "APP"
    private const val APP_FIELDS = 10
    private const val MAX_VERSION_NAME = 128
    private const val BYTE_ORDER_MARK = "\uFEFF"
    private val WHOLE_NUMBER = Regex("""\d{1,18}""")
    private val CONTROL = Regex("""\p{Cntrl}""")

    fun parse(text: String): AppList? {
        val lines = text.removePrefix(BYTE_ORDER_MARK).split('\n').map { it.removeSuffix("\r") }
        val headIndex = lines.indexOfFirst { it.isNotBlank() }
        val head = lines.getOrNull(headIndex)?.split('\t')?.takeIf { it.size >= 3 && it[0] == APPS } ?: return null
        val apps = mutableListOf<InstalledApp>()
        val skipped = mutableListOf<SkippedLine>()
        val seen = HashSet<String>()
        lines.forEachIndexed { index, line ->
            if (index <= headIndex || line.isBlank()) return@forEachIndexed
            val fields = line.split('\t')
            if (fields[0] != APP) return@forEachIndexed
            val number = index + 1
            when {
                apps.size >= MAX_APPS -> skipped += SkippedLine(number, "more than $MAX_APPS apps")
                fields.size < APP_FIELDS -> skipped += SkippedLine(number, "${fields.size} fields, not $APP_FIELDS")
                else -> {
                    val app = appOf(fields)
                    when {
                        app == null -> skipped += SkippedLine(number, "package or number not valid")
                        !seen.add(app.packageName) -> skipped += SkippedLine(number, "app listed twice")
                        else -> apps += app
                    }
                }
            }
        }
        return AppList(head[1].toLongOrNull() ?: 0L, head[2], apps, skipped)
    }

    private fun appOf(f: List<String>): InstalledApp? {
        val pkg = f[1]
        if (!AppNames.isValidPackage(pkg)) return null
        val numbers = listOf(f[2], f[3], f[6], f[7], f[8])
        if (numbers.any { it != AppNames.NONE && !WHOLE_NUMBER.matches(it) }) return null
        return InstalledApp(
            packageName = pkg,
            uid = f[2].takeIf { it != AppNames.NONE }?.toIntOrNull(),
            versionCode = number(f[3]),
            versionName = f[4].takeIf { it != AppNames.NONE }?.replace(CONTROL, "")?.take(MAX_VERSION_NAME)?.takeIf { it.isNotBlank() },
            installer = f[5].takeIf { it != AppNames.NONE && AppNames.isValidPackage(it) },
            apkBytes = number(f[6]),
            dataBytes = number(f[7]),
            cacheBytes = number(f[8]),
            flags = AppFlag.parse(f[9]),
        )
    }

    private fun number(value: String): Long? = value.takeIf { it != AppNames.NONE }?.toLongOrNull()
}
