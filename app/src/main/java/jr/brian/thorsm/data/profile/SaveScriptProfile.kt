package jr.brian.thorsm.data.profile

/**
 * savescript_ctl.sh's commands. The ids are stored in the run history, so they never change once shipped. START, STOP,
 * REPORT, the autostart toggles and UNINSTALL share AynRamScript's ids, so screens label and place them the same way.
 */
object SaveScriptCommands {
    val START = ScriptCommandSpec("START", "start", listOf("savescript_run.sh"), CommandKind.START)
    val STOP = ScriptCommandSpec("STOP", "stop", listOf("savescript_stop.sh"), CommandKind.STOP)
    val BACKUP_NOW = ScriptCommandSpec("BACKUP_NOW", "now all", listOf("savescript_now.sh"), CommandKind.ONESHOT)
    val REPORT = ScriptCommandSpec("REPORT", "report", listOf("savescript_report.sh"), CommandKind.REPORT)

    /** Writes savescript_list.txt (one SNAP line per snapshot) for the snapshot browser. No launcher ships for it. */
    val LIST = ScriptCommandSpec("LIST", "list", emptyList(), CommandKind.LIST, outputFile = "savescript_list.txt")

    /**
     * Writes savescript_games.txt: every emulator's games (one GAME line per save, state set, shared data or memory card)
     * for the games picker. No launcher ships for it.
     */
    val GAMES = ScriptCommandSpec("GAMES", "games all", emptyList(), CommandKind.LIST, outputFile = "savescript_games.txt")

    /**
     * Puts a snapshot back: `restore <emu> <id>`, with the two values added by [restore]. SaveScript checks the snapshot
     * against its manifest, closes the emulator, keeps the current files in a pre-restore snapshot, then copies. No
     * launcher ships for it.
     */
    val RESTORE = ScriptCommandSpec("RESTORE", "restore", emptyList(), CommandKind.RESTORE)

    /**
     * The dry run of a copy (move) of one PC game's save into another app or container: reads savescript_move_request.txt
     * (the key holds `/`, `:` and spaces, so it isn't an argument) and writes savescript_move.txt. No launcher ships.
     */
    val MOVE_PLAN = ScriptCommandSpec("MOVE_PLAN", "move request plan", emptyList(), CommandKind.LIST, outputFile = "savescript_move.txt")

    /** The copy itself: closes the target app, takes a pre-move snapshot, copies, and writes savescript_move.txt. */
    val MOVE = ScriptCommandSpec("MOVE", "move request", emptyList(), CommandKind.RESTORE)

    /**
     * Exports one snapshot to a `.savescript.tar` in Download/SaveScript-export: reads savescript_export_request.txt
     * and writes savescript_transfer.txt. No launcher ships for it.
     */
    val EXPORT = ScriptCommandSpec("EXPORT", "export request", emptyList(), CommandKind.RESTORE)

    /**
     * The dry run of an import: reads savescript_import_request.txt (the file's path can hold spaces, so it isn't an
     * argument) and writes savescript_transfer.txt with the snapshot, the apps it can go to and their profiles.
     */
    val IMPORT_PLAN = ScriptCommandSpec(
        "IMPORT_PLAN", "import request plan", emptyList(), CommandKind.LIST, outputFile = "savescript_transfer.txt",
    )

    /** The import itself: adds the file's snapshot to this device's backups as `<id>-imported`. It never restores. */
    val IMPORT = ScriptCommandSpec("IMPORT", "import request", emptyList(), CommandKind.RESTORE)

    /** Writes savescript_apps.txt: the apps the user installed, with their sizes, for the app backup picker. */
    val APP_LIST = ScriptCommandSpec("APP_LIST", "applist", emptyList(), CommandKind.LIST, outputFile = "savescript_apps.txt")

    /**
     * Backs up the app named in savescript_app_request.txt (its APKs, data, Android/data and obb) to the snapshots
     * folder's `_apps`. It takes minutes for a big app, so ThorSM starts it in the background and follows
     * savescript_progress.txt. No launcher ships for it.
     */
    val APP_BACKUP = ScriptCommandSpec("APP_BACKUP", "appbackup request", emptyList(), CommandKind.RESTORE)

    /**
     * Puts back the app backup named in savescript_app_request.txt (`APP` and `ID`): reinstalls its APKs (a downgrade
     * is allowed), then its data, Android/data, obb and permissions, backing up an installed app first. In the
     * background like [APP_BACKUP], following savescript_progress.txt. No launcher ships for it.
     */
    val APP_RESTORE = ScriptCommandSpec("APP_RESTORE", "apprestore request", emptyList(), CommandKind.RESTORE)

    /**
     * Writes savescript_sync.txt: every sync group's state, its two apps' saves and its last sync. Changes nothing. No
     * launcher ships for it.
     */
    val SYNC_STATUS = ScriptCommandSpec("SYNC_STATUS", "sync status", emptyList(), CommandKind.LIST, outputFile = "savescript_sync.txt")

    /**
     * Copies a linked game's save from the app named in savescript_sync_request.txt (`GROUP`, `SRC`) into the other one,
     * keeping the target's save in a pre-sync snapshot first. Answers in savescript_sync.txt. No launcher ships for it.
     */
    val SYNC = ScriptCommandSpec("SYNC", "sync request", emptyList(), CommandKind.RESTORE)

    /** [RESTORE] for [emulator]'s snapshot [snapshot]; null when either isn't a safe id (see [ScriptCommandSpec.withValues]). */
    fun restore(emulator: String, snapshot: String): ScriptCommandSpec? = RESTORE.withValues(listOf(emulator, snapshot))
    val AUTOSTART_ON = ScriptCommandSpec(
        "AUTOSTART_ON", "autostart on", listOf("savescript_autostart_on.sh"), CommandKind.TOGGLE, turnsOn = true,
    )
    val AUTOSTART_OFF = ScriptCommandSpec(
        "AUTOSTART_OFF", "autostart off", listOf("savescript_autostart_off.sh"), CommandKind.TOGGLE, turnsOn = false,
    )
    val UNINSTALL = ScriptCommandSpec("UNINSTALL", "uninstall", listOf("savescript_uninstall.sh"), CommandKind.ONESHOT)
}

/**
 * BrianJr03/save-script: versioned snapshots of emulator saves (see its savescript_ctl.sh). One release zip for every
 * device, so no variants. `start` copies the watcher (savescript_watch.sh) and what it runs to
 * /data/local/tmp/savescript and starts it there; autostart adds one line ending in `# savescript` to
 * /data/boot_start.sh, the file AynRamScript also writes, and both are told apart by their own match words.
 */
val SaveScriptProfile = ScriptProfile(
    id = "savescript",
    name = "SaveScript",
    repo = "BrianJr03/save-script",
    assetPattern = "SaveScript.zip",
    zipRoot = "SAVESCRIPT/",
    installDir = "SaveScript",
    legacyFolder = null,
    variants = emptyList(),
    autoVariant = null,
    entry = "savescript_ctl.sh",
    launchers = listOf(
        "savescript_run.sh", "savescript_stop.sh", "savescript_now.sh", "savescript_report.sh",
        "savescript_autostart_on.sh", "savescript_autostart_off.sh", "savescript_uninstall.sh",
    ),
    scriptFiles = listOf(
        "savescript_ctl.sh", "savescript_service.sh", "savescript_watch.sh", "savescript_restore.sh", "savescript_resolve.sh",
    ),
    userFiles = listOf(
        "savescript.conf", "savescript_status.txt", "savescript_report.txt", "savescript_list.txt", "savescript_games.txt",
        "savescript_move_request.txt", "savescript_move.txt", "savescript_export_request.txt", "savescript_import_request.txt",
        "savescript_transfer.txt", "savescript_app_request.txt", "savescript_sync_request.txt", "savescript_sync.txt",
    ),
    // `games` writes savescript_games.txt.tmp and renames it. The log lives in /data/local/tmp/savescript; listed in case a
    // version writes it next to its files.
    // `applist` writes savescript_apps.txt, and the long commands (snapshots, restore, copy, export, import, app backup and
    // restore) write savescript_progress.txt, each through a .tmp and a rename.
    writtenFiles = listOf(
        "savescript_games.txt.tmp", "savescript_log.txt", "savescript_move.txt.tmp", "savescript_transfer.txt.tmp",
        "savescript_apps.txt.tmp", "savescript_progress.txt", "savescript_progress.txt.tmp", "savescript_sync.txt.tmp",
    ),
    status = StatusSpec("savescript_status.txt", StatusFormat.AYNRAMSCRIPT),
    // Settings with no card of their own; DEST (a path), the watcher's timing (SETTLE, OPEN_*, CLOSE_ADJ), AUTOSTART (the
    // autostart commands) and EXCLUDE_ lines stay in the file.
    config = ConfigSpec(
        "savescript.conf",
        example = "savescript.conf.example",
        keys = listOf(
            ConfKey("STATES", ConfKeyType.Toggle(on = "1", off = "0"), default = "0"),
            ConfKey("KEEP", ConfKeyType.Number(listOf(3, 5, 10, 20, 50), min = 1, max = 999), default = "10"),
            ConfKey("KEEP_DAILY", ConfKeyType.Number(listOf(0, 3, 7, 14, 30), min = 0, max = 999, zeroIsOff = true), default = "7"),
            ConfKey("INTERVAL", ConfKeyType.Number(listOf(0, 10, 15, 30, 60), min = 0, max = 1440, zeroIsOff = true), default = "30"),
            ConfKey("AZAHAR_FULL_SDMC", ConfKeyType.Toggle(on = "1", off = "0"), default = "0"),
        ),
    ),
    // `ENABLED=retroarch,ppsspp,...` picks from the `EMU_<id>="<package>|<saves>|<states>"` lines.
    watchList = WatchListSpec(enabledKey = "ENABLED", itemPrefix = "EMU_", emptyMeansAll = true),
    // `GAMES_retroarch="Pokemon Emerald (USA)|_shared"` picks the emulator's games; without the line none are backed up.
    // GameHub Lite and GameNative (SaveScript 0.1.5) and DroidDeck (0.1.6) list PC games keyed
    // `<container>:<path in drive_c>`.
    games = GamesSpec(
        commandId = SaveScriptCommands.GAMES.id,
        keyPrefix = "GAMES_",
        sharedKey = "_shared",
        pcEmulators = setOf("gamehub_lite", "gamenative", "droiddeck"),
        // `games <emu>` (0.1.7) makes one emulator's lines and merges them into the file; 0.1.6 and older drop the rest.
        perEmulator = PerEmulatorGames(args = "games", sinceVersion = "0.1.7"),
    ),
    // `list` writes savescript_list.txt; snapshots live in DEST (default /sdcard/SaveBackups) as <emu>/<id>.tar.gz or a
    // folder, each with <emu>/<id>.meta.
    snapshots = SnapshotsSpec(
        listCommandId = SaveScriptCommands.LIST.id,
        restoreCommandId = SaveScriptCommands.RESTORE.id,
        destKey = "DEST",
        defaultDest = "/sdcard/SaveBackups",
        moveRequestFile = "savescript_move_request.txt",
        movePlanCommandId = SaveScriptCommands.MOVE_PLAN.id,
        moveCommandId = SaveScriptCommands.MOVE.id,
        // Export and import (save-script #78): request files, then `export request` or `import request [plan]`, each
        // answering in savescript_transfer.txt.
        exportRequestFile = "savescript_export_request.txt",
        exportCommandId = SaveScriptCommands.EXPORT.id,
        importRequestFile = "savescript_import_request.txt",
        importPlanCommandId = SaveScriptCommands.IMPORT_PLAN.id,
        importCommandId = SaveScriptCommands.IMPORT.id,
    ),
    // `PC_MAX_MB=50` caps each PC game's saves (bigger ones are listed, not backed up); `PC_STEAM_CLOUD=backup|skip`
    // says whether games with Steam Cloud are backed up. Versions that know them have the lines in the example.
    pcBackup = PcBackupSpec(
        sizeKey = "PC_MAX_MB",
        sizeChoicesMb = listOf(10, 20, 50, 100, 200),
        defaultSizeMb = 50,
        steamCloudKey = "PC_STEAM_CLOUD",
        steamCloudBackup = "backup",
        steamCloudSkip = "skip",
        since = KeyedValue("savescript.conf.example", "PC_MAX_MB"),
    ),
    // Whole app backups (save-script #88, #90, #94): `applist`, then `appbackup request` or `apprestore request` in the
    // background. Versions that have them have APP_KEEP (backups kept per app, 3 by default) in the example settings.
    // GameHub Lite and GameNative keep game installs in their data, which a backup leaves out unless asked to keep them.
    appBackups = AppBackupsSpec(
        listCommandId = SaveScriptCommands.APP_LIST.id,
        backupCommandId = SaveScriptCommands.APP_BACKUP.id,
        restoreCommandId = SaveScriptCommands.APP_RESTORE.id,
        requestFile = "savescript_app_request.txt",
        gameFilesApps = setOf("gamehub.lite", "app.gamenative"),
        keepKey = "APP_KEEP",
        defaultKeep = 3,
        keepChoices = listOf(1, 2, 3, 5, 10),
        since = KeyedValue("savescript.conf.example", "APP_KEEP"),
    ),
    // The long commands (save-script #97) write savescript_progress.txt through savescript_progress.sh; a version
    // without that file writes none.
    progress = ProgressSpec(
        file = "savescript_progress.txt",
        writer = "savescript_progress.sh",
        commandIds = setOf(
            SaveScriptCommands.BACKUP_NOW.id, SaveScriptCommands.RESTORE.id, SaveScriptCommands.MOVE.id,
            SaveScriptCommands.EXPORT.id, SaveScriptCommands.IMPORT.id, SaveScriptCommands.APP_BACKUP.id,
            SaveScriptCommands.APP_RESTORE.id,
        ),
    ),
    // Save sync (save-script #112, 0.1.11): `SYNC_<id>="bananative=<title id>|asterwake=<title id>"` links a Switch 2
    // game across Banana Native and Asterwake; `sync status` and `sync request` answer in savescript_sync.txt.
    sync = SyncSpec(
        masterKey = "SYNC",
        groupPrefix = "SYNC_",
        family = listOf("bananative", "asterwake"),
        statusCommandId = SaveScriptCommands.SYNC_STATUS.id,
        requestCommandId = SaveScriptCommands.SYNC.id,
        requestFile = "savescript_sync_request.txt",
        minVersion = "0.1.12",
    ),
    reportFile = "savescript_report.txt",
    appsListFile = null,
    windowFile = null,
    runtime = RuntimeSpec(
        dir = "/data/local/tmp/savescript",
        pidFile = "watch.lock/pid",
        cmdlineMatch = "savescript_watch",
        modeFile = null,
        logFile = "savescript_log.txt",
        // A timeline of backups and restores, not memory readings: Performance shows it as events.
        logFormat = LogFormat.SAVESCRIPT,
        bootHook = "/data/boot_start.sh",
        bootMatch = "savescript_watch",
        // The files `start` copies into the runtime folder that decide what the watcher does.
        fingerprintFiles = listOf("savescript_ctl.sh", "savescript_watch.sh", "savescript_service.sh"),
        version = KeyedValue("savescript_ctl.sh", "VERSION"),
        variant = null,
    ),
    commands = listOf(
        SaveScriptCommands.START, SaveScriptCommands.STOP, SaveScriptCommands.BACKUP_NOW, SaveScriptCommands.REPORT,
        SaveScriptCommands.LIST, SaveScriptCommands.GAMES, SaveScriptCommands.RESTORE, SaveScriptCommands.MOVE_PLAN,
        SaveScriptCommands.MOVE, SaveScriptCommands.EXPORT, SaveScriptCommands.IMPORT_PLAN, SaveScriptCommands.IMPORT,
        SaveScriptCommands.APP_LIST, SaveScriptCommands.APP_BACKUP, SaveScriptCommands.APP_RESTORE,
        SaveScriptCommands.SYNC_STATUS, SaveScriptCommands.SYNC, SaveScriptCommands.AUTOSTART_ON, SaveScriptCommands.AUTOSTART_OFF, SaveScriptCommands.UNINSTALL,
    ),
)
