package jr.brian.thorsm.data.profile

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.apps.AppNames
import jr.brian.thorsm.data.conf.ConfKeys
import jr.brian.thorsm.data.conf.WatchListParser

/**
 * Checks that a profile's names and paths are safe to put in root shell commands and file paths: names are single
 * safe path segments ([ShellSafe.isSafeName]), runtime paths are absolute and free of shell metacharacters, and ids are
 * unique. Built-in profiles are checked at startup; a profile loaded from a manifest later must pass the same checks.
 */
object ProfileValidator {
    private val ABSOLUTE_PATH = Regex("""/[A-Za-z0-9._/-]+""")
    private val SHELL_WORD = Regex("""[A-Za-z0-9._-]+""")
    private val CONFIG_KEY = Regex("""[A-Za-z_][A-Za-z0-9_]*""")
    private val ARGS = Regex("""[A-Za-z0-9._ -]+""")
    private const val PARENT_DIR = ".."
    private const val ZIP_ROOT_END = "/"
    private const val GAMES_KEY_SEPARATOR = '|'

    /** Every problem with [profiles], one line each; empty when all are fine. */
    fun problems(profiles: List<ScriptProfile>): List<String> {
        val duplicates = profiles.groupBy { it.id }.filterValues { it.size > 1 }.keys.map { "duplicate profile id $it" }
        return duplicates + profiles.flatMap(::problems)
    }

    /** Every problem with [profile], each line starting with its id. */
    fun problems(profile: ScriptProfile): List<String> = buildList {
        fun name(what: String, value: String?) {
            if (value != null && !ShellSafe.isSafeName(value)) add("${profile.id}: $what '$value' is not a safe file name")
        }
        fun path(what: String, value: String?) {
            if (value != null && !isSafeAbsolutePath(value)) add("${profile.id}: $what '$value' is not a safe absolute path")
        }
        fun word(what: String, value: String?, pattern: Regex = SHELL_WORD) {
            if (value != null && !pattern.matches(value)) add("${profile.id}: $what '$value' is not a plain word")
        }

        name("id", profile.id)
        name("install folder", profile.installDir)
        name("legacy folder", profile.legacyFolder)
        name("entry", profile.entry)
        if (!profile.zipRoot.endsWith(ZIP_ROOT_END)) add("${profile.id}: zip root '${profile.zipRoot}' must end with /")
        name("zip root", profile.zipRoot.removeSuffix(ZIP_ROOT_END))
        profile.launchers.forEach { name("launcher", it) }
        profile.scriptFiles.forEach { name("script file", it) }
        profile.userFiles.forEach { name("user file", it) }
        profile.writtenFiles.forEach { name("written file", it) }
        name("status file", profile.status.file)
        name("config file", profile.config?.file)
        name("config example", profile.config?.example)
        profile.config?.keys?.forEach { key ->
            word("config key", key.key, CONFIG_KEY)
            ConfKeys.values(key.type).forEach { word("config value", it) }
            if (!ConfKeys.isValid(key.type, key.default)) add("${profile.id}: config key ${key.key} default '${key.default}' is not one of its values")
        }
        profile.config?.keys?.groupBy { it.key }?.filterValues { it.size > 1 }?.keys?.forEach { add("${profile.id}: duplicate config key $it") }
        name("report file", profile.reportFile)
        name("apps list file", profile.appsListFile)
        name("window file", profile.windowFile)
        profile.windowSkip?.let {
            name("window skip argument", it.arg)
            word("window skip key", it.confKey, CONFIG_KEY)
            word("window skip value", it.confOff)
            if (profile.windowFile == null) add("${profile.id}: window skip without a window file")
        }
        profile.startEnv.forEach {
            if (!ShellSafe.isSafeAssignment(it)) add("${profile.id}: start setting '$it' is not a NAME=value word")
        }
        profile.lock?.let {
            name("lock argument", it.arg)
            word("unlock command args", it.unlock.args, ARGS)
            path("lock state file", it.stateFile)
            name("lock value file", it.since.file)
            word("lock value key", it.since.key, CONFIG_KEY)
        }
        profile.notification?.let {
            word("notification key", it.key, CONFIG_KEY)
            word("notification off value", it.off)
            name("notification value file", it.since.file)
            word("notification value key", it.since.key, CONFIG_KEY)
            if (profile.config == null) add("${profile.id}: notification without a settings file")
        }
        profile.pcBackup?.let {
            word("PC size key", it.sizeKey, CONFIG_KEY)
            word("PC Steam Cloud key", it.steamCloudKey, CONFIG_KEY)
            word("PC Steam Cloud backup value", it.steamCloudBackup)
            word("PC Steam Cloud skip value", it.steamCloudSkip)
            name("PC value file", it.since.file)
            word("PC value key", it.since.key, CONFIG_KEY)
            if (it.sizeChoicesMb.isEmpty() || it.sizeChoicesMb.any { mb -> mb <= 0 }) add("${profile.id}: PC size choices must be positive")
            if (it.defaultSizeMb !in it.sizeChoicesMb) add("${profile.id}: PC default size is not one of its choices")
            if (profile.config == null) add("${profile.id}: PC backup without a settings file")
        }
        profile.watchList?.let {
            word("watch list key", it.enabledKey, CONFIG_KEY)
            word("watch list prefix", it.itemPrefix, CONFIG_KEY)
        }
        profile.games?.let {
            word("games key prefix", it.keyPrefix, CONFIG_KEY)
            if (it.sharedKey.isEmpty() || GAMES_KEY_SEPARATOR in it.sharedKey) add("${profile.id}: games shared key '${it.sharedKey}' is not a key")
            it.pcEmulators.forEach { id -> if (!WatchListParser.isValidId(id)) add("${profile.id}: PC emulator '$id' is not an id") }
            if (profile.watchList == null) add("${profile.id}: games without a watch list")
            if (profile.gamesCommand(it) == null) add("${profile.id}: games command '${it.commandId}' is not a list command with an output file")
        }
        profile.snapshots?.let {
            word("snapshots folder key", it.destKey, CONFIG_KEY)
            path("snapshots folder", it.defaultDest)
            if (profile.config == null) add("${profile.id}: snapshots without a settings file")
            if (profile.snapshotsListCommand(it) == null) add("${profile.id}: snapshots list command '${it.listCommandId}' is not a list command with an output file")
            if (profile.restoreCommand(it) == null) add("${profile.id}: snapshots restore command '${it.restoreCommandId}' is not a restore command")
            name("move request file", it.moveRequestFile)
            if (it.moveRequestFile != null && it.moveRequestFile !in profile.userFiles) add("${profile.id}: move request file is not a user file")
            if (it.movePlanCommandId != null && profile.movePlanCommand(it) == null) add("${profile.id}: move plan command '${it.movePlanCommandId}' is not a list command with an output file")
            if (it.moveCommandId != null && profile.moveCommand(it) == null) add("${profile.id}: move command '${it.moveCommandId}' is not a restore command")
            listOfNotNull(it.exportRequestFile, it.importRequestFile).forEach { file ->
                name("transfer request file", file)
                if (file !in profile.userFiles) add("${profile.id}: transfer request file $file is not a user file")
            }
            if (it.exportCommandId != null && profile.exportCommand(it) == null) add("${profile.id}: export command '${it.exportCommandId}' is not a restore command")
            if (it.importPlanCommandId != null && profile.importPlanCommand(it) == null) add("${profile.id}: import plan command '${it.importPlanCommandId}' is not a list command with an output file")
            if (it.importCommandId != null && profile.importCommand(it) == null) add("${profile.id}: import command '${it.importCommandId}' is not a restore command")
        }
        profile.appBackups?.let {
            name("app request file", it.requestFile)
            if (it.requestFile !in profile.userFiles) add("${profile.id}: app request file is not a user file")
            if (profile.progress == null) add("${profile.id}: app backups without a progress file")
            name("app backups value file", it.since.file)
            word("app backups value key", it.since.key, CONFIG_KEY)
            it.gameFilesApps.forEach { pkg -> if (!AppNames.isValidPackage(pkg)) add("${profile.id}: game files app '$pkg' is not a package") }
            if (profile.snapshots == null) add("${profile.id}: app backups without snapshots")
            if (profile.appListCommand(it) == null) add("${profile.id}: app list command '${it.listCommandId}' is not a list command with an output file")
            if (profile.appBackupCommand(it) == null) add("${profile.id}: app backup command '${it.backupCommandId}' is not a restore command")
            word("app backups keep key", it.keepKey, CONFIG_KEY)
            if (it.defaultKeep < 1) add("${profile.id}: app backups keep at least one")
            if (it.keepChoices.isEmpty() || it.keepChoices.any { n -> n < 1 } || it.defaultKeep !in it.keepChoices) {
                add("${profile.id}: app backups keep choices must be positive and hold the default")
            }
            if (profile.appRestoreCommand(it) == null) add("${profile.id}: app restore command '${it.restoreCommandId}' is not a restore command")
        }
        profile.sync?.let {
            word("sync key", it.masterKey, CONFIG_KEY)
            word("sync prefix", it.groupPrefix, CONFIG_KEY)
            name("sync request file", it.requestFile)
            if (it.requestFile !in profile.userFiles) add("${profile.id}: sync request file is not a user file")
            if (it.family.size < 2 || it.family.any { id -> !WatchListParser.isValidId(id) }) add("${profile.id}: sync family must be two or more ids")
            if (profile.games == null) add("${profile.id}: sync without a games choice")
            if (profile.syncStatusCommand(it) == null) add("${profile.id}: sync status command '${it.statusCommandId}' is not a list command with an output file")
            if (profile.syncRequestCommand(it) == null) add("${profile.id}: sync request command '${it.requestCommandId}' is not a restore command")
        }
        profile.progress?.let {
            name("progress file", it.file)
            name("progress writer", it.writer)
            if (it.file !in profile.writtenFiles) add("${profile.id}: progress file is not a written file")
            it.commandIds.forEach { id -> if (profile.command(id) == null) add("${profile.id}: progress command '$id' is unknown") }
        }
        profile.variants.forEach { name("variant", it.key) }
        val hasPlaceholder = ScriptProfile.VARIANT_PLACEHOLDER in profile.assetPattern
        when {
            profile.variants.isEmpty() && hasPlaceholder -> add("${profile.id}: asset pattern has ${ScriptProfile.VARIANT_PLACEHOLDER} but no variants")
            profile.variants.isEmpty() -> name("asset name", profile.assetPattern)
            !hasPlaceholder -> add("${profile.id}: asset pattern has variants but no ${ScriptProfile.VARIANT_PLACEHOLDER}")
        }
        if (profile.autoVariant != null && profile.variant(profile.autoVariant) == null) {
            add("${profile.id}: auto variant '${profile.autoVariant}' is not one of its variants")
        }

        val runtime = profile.runtime
        path("runtime folder", runtime.dir)
        path("boot hook", runtime.bootHook)
        listOfNotNull(runtime.pidFile, runtime.modeFile, runtime.logFile).forEach { path("runtime file", runtime.path(it)) }
        runtime.fingerprintFiles.forEach { name("fingerprint file", it) }
        listOfNotNull(runtime.version, runtime.variant).forEach {
            name("value file", it.file)
            word("value key", it.key, CONFIG_KEY)
        }
        word("cmdline match", runtime.cmdlineMatch)
        word("boot match", runtime.bootMatch)

        profile.commands.groupBy { it.id }.filterValues { it.size > 1 }.keys.forEach { add("${profile.id}: duplicate command id $it") }
        profile.commands.forEach { command ->
            word("command id", command.id)
            word("command args", command.args, ARGS)
            command.launchers.forEach { name("command launcher", it) }
            name("command output file", command.outputFile)
        }
    }

    private fun isSafeAbsolutePath(path: String): Boolean =
        ABSOLUTE_PATH.matches(path) && path.split('/').none { it == PARENT_DIR }
}
