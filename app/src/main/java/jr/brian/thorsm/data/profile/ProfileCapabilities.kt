package jr.brian.thorsm.data.profile

/**
 * What a profile's screens can show, worked out from the profile's own data (never from its id), so a script that
 * lacks a file or command doesn't get a card that can't work.
 */
data class ProfileCapabilities(
    /** The watched-apps card and picker: an apps list to pick from, a settings file to save to, and the command that writes the list. */
    val watchedApps: Boolean,
    /** The watched-emulators card and picker: a watch list in a settings file that ThorSM can write. */
    val watchedEmulators: Boolean,
    /** Choosing each watched emulator's games: a games spec on that watch list, and the command that lists the games. */
    val games: Boolean,
    /** The live memory readings: the script is tuned to the device's RAM (its variants have RAM ranges). */
    val liveMemory: Boolean,
    /** The plus/basic mode: the script writes its mode and has a start command per mode. */
    val modes: Boolean,
    /** Performance's sessions and charts: a log in a format ThorSM can read. */
    val performanceLog: Boolean,
    /** Performance's live CPU and memory of the script: a pid file and a command line to tell the script's process by. */
    val processStats: Boolean,
    /** Tools' report card: a report command and the file it writes. */
    val report: Boolean,
    /** The snapshot browser and restore: a snapshots spec with its list and restore commands, and a settings file for the folder. */
    val snapshots: Boolean,
    /** The Uninstall section: an uninstall command. */
    val uninstall: Boolean,
    /** Backing up a whole app: an app backups spec with its list and backup commands, next to the snapshots. */
    val appBackups: Boolean = false,
    /**
     * The Sync groups card: a sync spec with its status and request commands, a request file ThorSM may write, and the
     * watch list and games lines a link adds to. Whether a version knows it is read from its settings (SyncConf).
     */
    val syncGroups: Boolean = false,
) {
    /** Tools has something to show. */
    val tools: Boolean get() = watchedApps || watchedEmulators || report || snapshots || appBackups || syncGroups

    /** Performance has something to show: the log's sessions, or the script's live use. */
    val performance: Boolean get() = performanceLog || processStats
}

val ScriptProfile.capabilities: ProfileCapabilities
    get() = ProfileCapabilities(
        watchedApps = appsListFile != null && config != null && firstCommand(CommandKind.LIST) != null,
        watchedEmulators = watchList != null && config != null,
        games = watchList != null && config != null && games?.let { gamesCommand(it) } != null,
        liveMemory = variants.any { it.match != null },
        modes = runtime.modeFile != null && commandsOf(CommandKind.START).mapNotNull { it.mode }.distinct().size > 1,
        performanceLog = runtime.logFile != null && runtime.logFormat != null,
        processStats = runtime.pidFile != null && runtime.cmdlineMatch != null,
        report = reportFile != null && firstCommand(CommandKind.REPORT) != null,
        snapshots = config != null && snapshots?.let { snapshotsListCommand(it) != null && restoreCommand(it) != null } == true,
        uninstall = command(AynRamScriptCommands.UNINSTALL.id) != null,
        appBackups = config != null && snapshots != null && progress != null &&
            appBackups?.let { appListCommand(it) != null && appBackupCommand(it) != null } == true,
        syncGroups = config != null && watchList != null && games?.let { gamesCommand(it) } != null &&
            sync?.let { syncStatusCommand(it) != null && syncRequestCommand(it) != null && it.requestFile in userFiles } == true,
    )
