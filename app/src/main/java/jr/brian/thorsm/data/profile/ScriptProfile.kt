package jr.brian.thorsm.data.profile

/**
 * Everything ThorSM needs to know about one root shell script: where its releases are, how a release zip is laid out,
 * which files are launchers, which belong to the user, and how to tell what is installed and running.
 *
 * Plain data with no Android types, shaped so a `thorsm.json` manifest can map onto it later. File names are bare
 * names inside a version folder unless the doc says otherwise.
 */
data class ScriptProfile(
    val id: String,
    val name: String,
    /** GitHub `owner/name` that publishes the releases. */
    val repo: String,
    /**
     * Release asset name with a `{variant}` placeholder, e.g. `AynRamScript-{variant}.zip` (see [variantKeyOf]). A
     * profile without [variants] has no placeholder: its pattern is the exact asset name, e.g. `SaveScript.zip`.
     */
    val assetPattern: String,
    /** The folder inside every release zip, with a trailing `/`. Its contents are installed flat. */
    val zipRoot: String,
    /**
     * The install root under Download: `Download/<installDir>/<tag>-<variant>/`, or `Download/<installDir>/<tag>/` for
     * a profile without [variants]. Matched case-insensitively.
     */
    val installDir: String,
    /** A manual install whose files sit right in the install root shows up as this folder name, if set. */
    val legacyFolder: String?,
    /** The release packages; empty when every release ships one zip for all devices. */
    val variants: List<ScriptVariant>,
    /** The variant that picks its own limits on the device; chosen when the RAM is unknown. */
    val autoVariant: String?,
    /** The control script every launcher and command runs. */
    val entry: String,
    /** The 2-line files the user picks in Run script as Root. The only files the installer rewrites. */
    val launchers: List<String>,
    /** The script itself. Never modified. */
    val scriptFiles: List<String>,
    /** Files that belong to the user, kept when a version is reinstalled. */
    val userFiles: List<String>,
    /**
     * Other files the script writes in a version folder: logs, and its own temporary copies while it rewrites a file.
     * Like [userFiles] and the files its commands write, they're left out of the check ThorSM makes before it runs a
     * version's files (`FolderHashes.excludedNames`).
     */
    val writtenFiles: List<String>,
    val status: StatusSpec,
    val config: ConfigSpec?,
    /** The list in [config] that picks which of its apps the script watches, e.g. SaveScript's emulators. */
    val watchList: WatchListSpec?,
    /** Per watch-list item, which of its games the script backs up (SaveScript's `GAMES_<id>` lines). */
    val games: GamesSpec?,
    /** The snapshots the script keeps and can put back (SaveScript's `list` and `restore`). */
    val snapshots: SnapshotsSpec?,
    /** Written by the report command. */
    val reportFile: String?,
    /** Written by the apps command: the installed packages, for the watched-apps picker. */
    val appsListFile: String?,
    /** While a version folder ships this file, `start` opens the script's own window and waits for it. */
    val windowFile: String?,
    val runtime: RuntimeSpec,
    /** The commands [entry] takes, in the order screens show them. */
    val commands: List<ScriptCommandSpec>,
    /** How a start can skip [windowFile]'s window; null when the script has no way to. */
    val windowSkip: WindowSkip? = null,
    /** `NAME=value` words put in front of every start, by ThorSM and by the launchers it rewrites. */
    val startEnv: List<String> = emptyList(),
    /** The script's own notification while it runs, turned off in [config]; null when it has no such setting. */
    val notification: ConfSwitch? = null,
    /** The size cap and Steam Cloud choice for PC emulator save backups in [config]; null when the script has neither. */
    val pcBackup: PcBackupSpec? = null,
    /** Backing up a whole app (SaveScript's `applist` and `appbackup request`); null when the script can't. */
    val appBackups: AppBackupsSpec? = null,
    /** How far the script's long commands are (SaveScript's savescript_progress.txt); null when it writes none. */
    val progress: ProgressSpec? = null,
    /**
     * The script's new-issue link for a device report (its issue template), which the Report card fills in from
     * [reportFile]; null when the script asks for none.
     */
    val deviceReportUrl: String? = null,
    /** How the script updates a version folder in place from its own menu; null when it can't. */
    val selfUpdate: SelfUpdateSpec? = null,
    /** Linking a game across apps so its save stays the same (SaveScript's `SYNC_` lines); null when the script can't. */
    val sync: SyncSpec? = null,
    /** How the script locks a version folder against other apps, and unlocks it; null when it can't. */
    val lock: LockSpec? = null,
) {
    /**
     * The variant an asset name stands for, matched the way ThorSM always has: the name must end with the text after
     * `{variant}` in [assetPattern], and the variant is what follows the last separator (the character before
     * `{variant}`) in front of that, or all of it when the pattern starts with `{variant}`. The prefix itself isn't
     * checked, since some releases put the tag in it (`AynRamScript-8.0-16gb.zip`).
     */
    fun variantKeyOf(assetName: String): String? {
        val placeholder = assetPattern.indexOf(VARIANT_PLACEHOLDER)
        if (placeholder < 0) return null
        val suffix = assetPattern.substring(placeholder + VARIANT_PLACEHOLDER.length)
        if (!assetName.endsWith(suffix)) return null
        val stem = assetName.removeSuffix(suffix)
        val key = if (placeholder == 0) stem else stem.substringAfterLast(assetPattern[placeholder - 1])
        return variants.firstOrNull { it.key == key }?.key
    }

    /** The variant whose RAM range holds [memTotalKb], or [autoVariant] when the RAM is unknown or nothing matches. */
    fun variantForMemTotal(memTotalKb: Long): String? {
        if (memTotalKb <= 0) return autoVariant
        return variants.firstOrNull { it.match?.matches(memTotalKb) == true }?.key ?: autoVariant
    }

    fun variant(key: String?): ScriptVariant? = variants.firstOrNull { it.key == key }

    /** The command stored as [id] (in the run history, for one), or null if this profile has none by that id. */
    fun command(id: String): ScriptCommandSpec? = commands.firstOrNull { it.id == id }

    /** Every command of [kind], in [commands] order. */
    fun commandsOf(kind: CommandKind): List<ScriptCommandSpec> = commands.filter { it.kind == kind }

    fun firstCommand(kind: CommandKind): ScriptCommandSpec? = commands.firstOrNull { it.kind == kind }

    /** The start command for [mode] (`plus`, `basic`). */
    fun startCommand(mode: String): ScriptCommandSpec? = commands.firstOrNull { it.isStart && it.mode == mode }

    /** [spec]'s list command, when this profile has it as a list command with an output file. */
    fun gamesCommand(spec: GamesSpec): ScriptCommandSpec? =
        command(spec.commandId)?.takeIf { it.kind == CommandKind.LIST && it.outputFile != null }

    /** [spec]'s list command, when this profile has it as a list command with an output file. */
    fun snapshotsListCommand(spec: SnapshotsSpec): ScriptCommandSpec? =
        command(spec.listCommandId)?.takeIf { it.kind == CommandKind.LIST && it.outputFile != null }

    /** [spec]'s dry run of a copy, when this profile has it as a list command with an output file. */
    fun movePlanCommand(spec: SnapshotsSpec): ScriptCommandSpec? =
        spec.movePlanCommandId?.let(::command)?.takeIf { it.kind == CommandKind.LIST && it.outputFile != null }

    /** [spec]'s copy command, when this profile has it as a restore command. */
    fun moveCommand(spec: SnapshotsSpec): ScriptCommandSpec? = spec.moveCommandId?.let(::command)?.takeIf { it.kind == CommandKind.RESTORE }

    /** [spec]'s export command, when this profile has it as a restore command (it runs like one). */
    fun exportCommand(spec: SnapshotsSpec): ScriptCommandSpec? = spec.exportCommandId?.let(::command)?.takeIf { it.kind == CommandKind.RESTORE }

    /** [spec]'s dry run of an import, when this profile has it as a list command with an output file. */
    fun importPlanCommand(spec: SnapshotsSpec): ScriptCommandSpec? =
        spec.importPlanCommandId?.let(::command)?.takeIf { it.kind == CommandKind.LIST && it.outputFile != null }

    /** [spec]'s import command, when this profile has it as a restore command. */
    fun importCommand(spec: SnapshotsSpec): ScriptCommandSpec? = spec.importCommandId?.let(::command)?.takeIf { it.kind == CommandKind.RESTORE }

    /** [spec]'s restore command, when this profile has it as a restore command. */
    fun restoreCommand(spec: SnapshotsSpec): ScriptCommandSpec? = command(spec.restoreCommandId)?.takeIf { it.kind == CommandKind.RESTORE }

    /** [spec]'s app list command, when this profile has it as a list command with an output file. */
    fun appListCommand(spec: AppBackupsSpec): ScriptCommandSpec? =
        command(spec.listCommandId)?.takeIf { it.kind == CommandKind.LIST && it.outputFile != null }

    /** [spec]'s backup command, when this profile has it as a restore command (it runs like one, in the background). */
    fun appBackupCommand(spec: AppBackupsSpec): ScriptCommandSpec? = command(spec.backupCommandId)?.takeIf { it.kind == CommandKind.RESTORE }

    /** [spec]'s app restore command, when this profile has it as a restore command (in the background too). */
    fun appRestoreCommand(spec: AppBackupsSpec): ScriptCommandSpec? = command(spec.restoreCommandId)?.takeIf { it.kind == CommandKind.RESTORE }

    /** [spec]'s status command, when this profile has it as a list command with an output file. */
    fun syncStatusCommand(spec: SyncSpec): ScriptCommandSpec? =
        command(spec.statusCommandId)?.takeIf { it.kind == CommandKind.LIST && it.outputFile != null }

    /** [spec]'s request command, when this profile has it as a restore command (it copies a save like one). */
    fun syncRequestCommand(spec: SyncSpec): ScriptCommandSpec? = command(spec.requestCommandId)?.takeIf { it.kind == CommandKind.RESTORE }

    /** The toggle command that turns its setting [on] or off. */
    fun toggleCommand(on: Boolean): ScriptCommandSpec? =
        commands.firstOrNull { it.kind == CommandKind.TOGGLE && it.turnsOn == on }

    companion object {
        /** Where the variant key goes in [assetPattern]. */
        const val VARIANT_PLACEHOLDER = "{variant}"
    }
}

/** One release package. [match] is null for a variant that isn't tied to the hardware (like `auto`). */
data class ScriptVariant(val key: String, val label: String, val match: VariantMatch?)

/** A hardware range a variant is built for. [minRamKb] is inclusive and [maxRamKb] exclusive (MemTotal, in kB). */
data class VariantMatch(val minRamKb: Long? = null, val maxRamKb: Long? = null) {
    fun matches(memTotalKb: Long): Boolean =
        (minRamKb == null || memTotalKb >= minRamKb) && (maxRamKb == null || memTotalKb < maxRamKb)
}

data class StatusSpec(val file: String, val format: StatusFormat)

enum class StatusFormat {
    /**
     * dropcache_status.txt: a title line, `<time>  <state>`, `autostart: on|off`, then the last lines of the log.
     * SaveScript's savescript_status.txt has the same layout (title line `SAVESCRIPT`).
     */
    AYNRAMSCRIPT,
}

enum class LogFormat {
    /** dropcache_log.txt: start/stop lines, periodic memory readings and drop events (see DropcacheLogParser). */
    DROPCACHE,

    /** savescript_log.txt: backups, skips, restores and other events, with no readings (see SaveScriptLogParser). */
    SAVESCRIPT,
}

/**
 * The user's `KEY=value` settings file, and the example it starts from. [keys] are the settings Settings shows as
 * generic rows: only the ones no dedicated card or picker covers.
 */
data class ConfigSpec(val file: String, val example: String?, val keys: List<ConfKey> = emptyList())

/**
 * One `KEY=value` setting the script reads, [default] being what it uses when no line sets it. A version shows it only
 * when its settings file or example mentions [key] (as `KEY=` or `#KEY=`), so older versions don't get keys they ignore.
 */
data class ConfKey(val key: String, val type: ConfKeyType, val default: String)

/** The values a [ConfKey] takes. Every value ThorSM writes is one of these, so it never needs quotes. */
sealed interface ConfKeyType {
    /** Two values, shown as On and Off. */
    data class Toggle(val on: String, val off: String) : ConfKeyType

    /** One of [values] (plain words). */
    data class Choice(val values: List<String>) : ConfKeyType

    /** A whole number in [min]..[max]; [choices] are the ones offered. [zeroIsOff] labels 0 as Off. */
    data class Number(val choices: List<Int>, val min: Int, val max: Int, val zeroIsOff: Boolean = false) : ConfKeyType
}

/**
 * A start skips the script's window when it gets [arg] after its own args (AynRamScript 8.8's `start [plus] nowindow`),
 * or when the settings file has `<confKey>=<confOff>` (`WINDOW=off`). Older versions don't know either, so [arg] is
 * only passed to a version whose control script mentions it.
 */
data class WindowSkip(val arg: String, val confKey: String, val confOff: String)

/**
 * A watch list in the settings file: one `<itemPrefix><id>="<package>|..."` line per app the script knows, and an
 * [enabledKey] line with the ids it acts on, separated by commas (SaveScript: `ENABLED=` and `EMU_<id>=` lines).
 */
data class WatchListSpec(
    val enabledKey: String,
    val itemPrefix: String,
    /** An empty (or missing) [enabledKey] means every item; otherwise it means none. */
    val emptyMeansAll: Boolean,
)

/**
 * The games choice: the [commandId] list command writes every watch-list item's games to its output file, and a
 * `<keyPrefix><id>="key1|key2"` line in the settings file picks the ones the script backs up. Without the line nothing
 * of that item is backed up. [sharedKey] is the unit that holds an item's shared system data rather than one game.
 * [pcEmulators] are the items that run Windows PC games in Wine containers, whose games are grouped by container.
 *
 * [perEmulator] says how a version makes one item's games alone and keeps the others' lines; null when no version can.
 */
data class GamesSpec(
    val commandId: String,
    val keyPrefix: String,
    val sharedKey: String,
    val pcEmulators: Set<String> = emptySet(),
    val perEmulator: PerEmulatorGames? = null,
)

/**
 * One item's games at a time: [args] with the item's id after it (`games droiddeck`), from the script's version
 * [sinceVersion] on (its runtime version line). Older versions take the same args but drop every other item's lines,
 * so they keep the whole-list command.
 */
data class PerEmulatorGames(val args: String, val sinceVersion: String)

/**
 * The snapshots a script keeps: the [listCommandId] list command writes one line per snapshot to its output file, and
 * the [restoreCommandId] restore command puts one back, given the watch-list item and the snapshot after its args
 * (`restore <emulator> <snapshot>`). [destKey] in the settings file names the folder that holds them ([defaultDest]
 * without it), one folder per item, each snapshot with a header file next to it.
 */
data class SnapshotsSpec(
    val listCommandId: String,
    val restoreCommandId: String,
    val destKey: String,
    val defaultDest: String,
    /**
     * Copying one PC game's save from a snapshot into another app or container: ThorSM writes [moveRequestFile], then
     * [movePlanCommandId] (a list command whose output file says what would change) and [moveCommandId] (the copy).
     * Null when the script can't.
     */
    val moveRequestFile: String? = null,
    val movePlanCommandId: String? = null,
    val moveCommandId: String? = null,
    /**
     * Exporting a snapshot to a file and importing one from another device: ThorSM writes [exportRequestFile] and runs
     * [exportCommandId], or writes [importRequestFile] and runs [importPlanCommandId] (a list command whose output file
     * is the answer for both) then [importCommandId]. Null when the script can't.
     */
    val exportRequestFile: String? = null,
    val exportCommandId: String? = null,
    val importRequestFile: String? = null,
    val importPlanCommandId: String? = null,
    val importCommandId: String? = null,
)

/**
 * Whole app backups: the [listCommandId] list command writes the user apps to its output file, and the
 * [backupCommandId] command backs up the app named in [requestFile] and [restoreCommandId] puts a backup named there
 * back, each writing how far it is to the profile's progress file ([ProgressSpec]) while it runs (it can take minutes,
 * so ThorSM starts it in the background and reads that file). The backups go to the snapshots folder, [keepKey] in the
 * settings file saying how many are kept per app ([defaultKeep] without a valid line; Settings offers [keepChoices]).
 * [gameFilesApps] are the apps
 * whose data holds game installs a backup leaves out unless asked to keep them. Only versions whose [since] line exists
 * know the commands.
 */
data class AppBackupsSpec(
    val listCommandId: String,
    val backupCommandId: String,
    val restoreCommandId: String,
    val requestFile: String,
    val gameFilesApps: Set<String>,
    val keepKey: String,
    val defaultKeep: Int,
    val keepChoices: List<Int>,
    val since: KeyedValue,
)

/**
 * The script's long commands write how far they are to [file], one line rewritten as they go. ThorSM starts the
 * [commandIds] commands in the background and follows that file, in versions that ship [writer] (older ones write no
 * progress, so they run and are waited for as before).
 */
data class ProgressSpec(
    val file: String,
    val writer: String,
    val commandIds: Set<String>,
)

/**
 * The script updates a version folder in place from its own menu (AynRamScript 9.1's `update`): it downloads the newest
 * release's zip for the folder's package and replaces each file [fileList] names, and [fileList] itself. The list's
 * first line is [header] with `{package}` and `{version}` filled in, then one `<sha256>  <name>` line per file. ThorSM
 * accepts such an update when every file matches the release's own list (`SelfUpdateCheck`).
 */
data class SelfUpdateSpec(val fileList: String, val header: String) {
    companion object {
        const val PACKAGE_PLACEHOLDER = "{package}"
        const val VERSION_PLACEHOLDER = "{version}"
    }
}

/**
 * A start with [arg] (AynRamScript 9.4's `start plus lock`, which its launchers pass) makes the folder it runs from
 * root-owned and read-only, except the settings file, and names that folder in [stateFile] (absolute, read as root).
 * ThorSM can't change such a folder until [unlock], a root command, puts its owners and modes back. ThorSM runs it only
 * from the installed copy of the entry script in the runtime folder, and only when that copy has [since]'s line.
 */
data class LockSpec(val arg: String, val unlock: ScriptCommandSpec, val stateFile: String, val since: KeyedValue)

/** A `KEY=value` line in one of the script's files, e.g. `VERSION=` in dropcache_body.sh. */
data class KeyedValue(val file: String, val key: String)

/**
 * An on/off setting in the settings file that is on by default: a `<key>=<off>` line turns it off, and without that
 * line it is on (AynRamScript 8.8's `NOTIFY=off`). Only versions whose [since] line exists know it.
 */
data class ConfSwitch(val key: String, val off: String, val since: KeyedValue)

/**
 * PC emulator save backups (SaveScript's `PC_MAX_MB=` and `PC_STEAM_CLOUD=`): [sizeKey] caps each game's saves at a
 * number of MB ([sizeChoicesMb] are the ones offered, [defaultSizeMb] applies without a valid line; bigger games are
 * listed but not backed up), and [steamCloudKey] is [steamCloudBackup] or [steamCloudSkip] for games that have Steam
 * Cloud ([steamCloudBackup] without a valid line). Only versions whose [since] line exists know them.
 */
data class PcBackupSpec(
    val sizeKey: String,
    val sizeChoicesMb: List<Int>,
    val defaultSizeMb: Int,
    val steamCloudKey: String,
    val steamCloudBackup: String,
    val steamCloudSkip: String,
    val since: KeyedValue,
)

/**
 * What is installed and running on the system. Relative names are inside [dir]; [bootHook] is absolute.
 * Detection is pid file plus a /proc cmdline match, with MD5s of [fingerprintFiles] to find the folder they came from.
 */
data class RuntimeSpec(
    val dir: String,
    val pidFile: String?,
    val cmdlineMatch: String?,
    val modeFile: String?,
    val logFile: String?,
    /** How [logFile] is written, so Performance can chart it; null when ThorSM can't read it. */
    val logFormat: LogFormat?,
    val bootHook: String?,
    val bootMatch: String?,
    /** Files the script copies from the version folder into [dir]; the same names in both places. */
    val fingerprintFiles: List<String>,
    /** The installed version, read from the copy in [dir] (and from the folder for a manual install). */
    val version: KeyedValue?,
    /** The installed variant, read the same way. */
    val variant: KeyedValue?,
    /** A file in [dir] whose first line is the version folder the installed copy came from; null when none is written. */
    val folderFile: String? = null,
) {
    /** [name] in [dir]. */
    fun path(name: String): String = "$dir/$name"
}
