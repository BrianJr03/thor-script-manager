package jr.brian.thorsm.data.profile

/** The four AynRamScript release packages. The RAM limits are the ones dropcache_tuning.sh's `auto` uses. */
object AynRamScriptVariants {
    val AUTO = ScriptVariant("auto", "Auto", match = null)
    val GB16 = ScriptVariant("16gb", "16 GB", VariantMatch(minRamKb = 14_000_000))
    val GB12 = ScriptVariant("12gb", "12 GB", VariantMatch(minRamKb = 10_000_000, maxRamKb = 14_000_000))
    val GB8 = ScriptVariant("8gb", "8 GB", VariantMatch(maxRamKb = 10_000_000))
}

/**
 * dropcache_ctl.sh's commands. The ids are the names the run history has always stored, so they never change. Without
 * root the first launcher a version folder has wins (releases renamed and dropped some launchers over time).
 */
object AynRamScriptCommands {
    const val MODE_PLUS = "plus"
    const val MODE_BASIC = "basic"

    val START_PLUS = ScriptCommandSpec(
        "START_PLUS", "start plus", listOf("dropcache_run_plus.sh"), CommandKind.START, mode = MODE_PLUS,
    )
    val START = ScriptCommandSpec(
        "START", "start", listOf("dropcache_run_basic.sh", "dropcache_run.sh"), CommandKind.START, mode = MODE_BASIC,
    )
    val STOP = ScriptCommandSpec("STOP", "stop", listOf("dropcache_stop.sh"), CommandKind.STOP)
    val REPORT = ScriptCommandSpec("REPORT", "report", listOf("dropcache_report.sh"), CommandKind.REPORT)
    val APPS = ScriptCommandSpec("APPS", "apps", listOf("dropcache_apps.sh"), CommandKind.LIST)
    val AUTOSTART_ON = ScriptCommandSpec(
        "AUTOSTART_ON", "autostart on", listOf("dropcache_autostart_on.sh"), CommandKind.TOGGLE, turnsOn = true,
    )
    val AUTOSTART_OFF = ScriptCommandSpec(
        "AUTOSTART_OFF", "autostart off", listOf("dropcache_autostart_off.sh"), CommandKind.TOGGLE, turnsOn = false,
    )
    val UNINSTALL = ScriptCommandSpec("UNINSTALL", "uninstall", listOf("dropcache_uninstall.sh"), CommandKind.ONESHOT)

    /** 9.4 and later. Not one of the profile's commands: ThorSM runs it itself before it changes a locked folder. */
    val UNLOCK = ScriptCommandSpec("UNLOCK", "unlock", emptyList(), CommandKind.ONESHOT)
}

/** asa07-salihg/AynRamScript (see its dropcache_ctl.sh), the script ThorSM was built for. */
val AynRamScriptProfile = ScriptProfile(
    id = "aynramscript",
    name = "AynRamScript",
    repo = "asa07-salihg/AynRamScript",
    assetPattern = "AynRamScript-{variant}.zip",
    zipRoot = "AYNRAMSCRIPT/",
    installDir = "AynRamScript",
    legacyFolder = "AYNRAMSCRIPT",
    variants = listOf(AynRamScriptVariants.AUTO, AynRamScriptVariants.GB16, AynRamScriptVariants.GB12, AynRamScriptVariants.GB8),
    autoVariant = AynRamScriptVariants.AUTO.key,
    entry = "dropcache_ctl.sh",
    // Up to 8.5 a release ships all but dropcache_run_basic.sh; 8.6 ships run_plus, run_basic, stop, report and uninstall.
    // 9.1 adds dropcache_update.sh, which otherwise runs the most recently changed dropcache_ctl.sh on the device.
    launchers = listOf(
        "dropcache_run_plus.sh", "dropcache_run.sh", "dropcache_run_basic.sh", "dropcache_stop.sh", "dropcache_report.sh",
        "dropcache_apps.sh", "dropcache_autostart_on.sh", "dropcache_autostart_off.sh", "dropcache_uninstall.sh",
        "dropcache_update.sh",
    ),
    scriptFiles = listOf("dropcache_ctl.sh", "dropcache_body.sh", "dropcache_tuning.sh"),
    userFiles = listOf("dropcache.conf", "dropcache_status.txt", "dropcache_report.txt", "dropcache_apps.txt"),
    // set_conf writes dropcache.conf.new and renames it. The log and mode file live in /data/local/tmp; listed in case a
    // version writes them next to its files.
    writtenFiles = listOf("dropcache.conf.new", "dropcache_log.txt", "dropcache.mode"),
    status = StatusSpec("dropcache_status.txt", StatusFormat.AYNRAMSCRIPT),
    // Settings with no card of their own (dropcache_body.sh's read_config). The MB limits, FAST_POLL and REREAD_MB stay
    // in the file: their defaults come from each package's dropcache_tuning.sh.
    config = ConfigSpec(
        "dropcache.conf",
        example = "dropcache.conf.example",
        keys = listOf(
            ConfKey("PLUS_ZONE", ConfKeyType.Choice(listOf("normal", "movable")), default = "normal"),
            ConfKey("PLUS_RESTORE", ConfKeyType.Toggle(on = "1", off = "0"), default = "1"),
        ),
    ),
    watchList = null,
    games = null,
    snapshots = null,
    reportFile = "dropcache_report.txt",
    appsListFile = "dropcache_apps.txt",
    windowFile = "dropcache_picker.dex",
    runtime = RuntimeSpec(
        dir = "/data/local/tmp",
        pidFile = "dropcache.lock/pid",
        cmdlineMatch = "dropcache_body",
        modeFile = "dropcache.mode",
        logFile = "dropcache_log.txt",
        logFormat = LogFormat.DROPCACHE,
        bootHook = "/data/boot_start.sh",
        bootMatch = "dropcache_body",
        fingerprintFiles = listOf("dropcache_body.sh", "dropcache_tuning.sh"),
        version = KeyedValue("dropcache_body.sh", "VERSION"),
        variant = KeyedValue("dropcache_tuning.sh", "TUNING"),
        // 8.8 and later. Older versions leave it as it was, so it only counts when its folder is the installed version.
        folderFile = "dropcache.folder",
    ),
    commands = listOf(
        AynRamScriptCommands.START_PLUS, AynRamScriptCommands.START, AynRamScriptCommands.STOP, AynRamScriptCommands.REPORT,
        AynRamScriptCommands.APPS, AynRamScriptCommands.AUTOSTART_ON, AynRamScriptCommands.AUTOSTART_OFF,
        AynRamScriptCommands.UNINSTALL,
    ),
    // 8.8 and later: `start [plus] nowindow`, or WINDOW=off in dropcache.conf.
    windowSkip = WindowSkip(arg = "nowindow", confKey = "WINDOW", confOff = "off"),
    // 9.1 and later: without it a start looks for a newer dropcache_ctl.sh elsewhere on storage and runs that one,
    // unchecked. Older versions ignore it.
    startEnv = listOf("AYNRAM_NEWEST=1"),
    // 8.8 and later: NOTIFY=off in dropcache.conf; dropcache_body.sh sets the default (NOTIFY=on).
    notification = ConfSwitch(key = "NOTIFY", off = "off", since = KeyedValue("dropcache_body.sh", "NOTIFY")),
    // 8.9 and later ask every user to send dropcache_report.txt with this template.
    deviceReportUrl = "https://github.com/asa07-salihg/AynRamScript/issues/new?template=device_report.md",
    // 9.1 and later: `dropcache_ctl.sh update` (Check for updates in its menu, or dropcache_update.sh).
    selfUpdate = SelfUpdateSpec(
        fileList = "dropcache_files.txt",
        header = "# AynRamScript files, package {package}, version {version}",
    ),
    // 9.4 and later: the launchers start with `lock`. Its dropcache_ctl.sh names the state file on its LOCKF line.
    lock = LockSpec(
        arg = "lock",
        unlock = AynRamScriptCommands.UNLOCK,
        stateFile = "/data/local/tmp/dropcache.locked",
        since = KeyedValue("dropcache_ctl.sh", "LOCKF"),
    ),
)
