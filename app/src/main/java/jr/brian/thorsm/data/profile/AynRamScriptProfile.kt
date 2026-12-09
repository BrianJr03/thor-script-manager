package jr.brian.thorsm.data.profile

/** The four AynRamScript release packages. The RAM limits are the ones dropcache_tuning.sh's `auto` uses. */
object AynRamScriptVariants {
    val AUTO = ScriptVariant("auto", "Auto", match = null)
    val GB16 = ScriptVariant("16gb", "16 GB", VariantMatch(minRamKb = 14_000_000))
    val GB12 = ScriptVariant("12gb", "12 GB", VariantMatch(minRamKb = 10_000_000, maxRamKb = 14_000_000))
    val GB8 = ScriptVariant("8gb", "8 GB", VariantMatch(maxRamKb = 10_000_000))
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
    launchers = listOf(
        "dropcache_run_plus.sh", "dropcache_run.sh", "dropcache_run_basic.sh", "dropcache_stop.sh", "dropcache_report.sh",
        "dropcache_apps.sh", "dropcache_autostart_on.sh", "dropcache_autostart_off.sh", "dropcache_uninstall.sh",
    ),
    scriptFiles = listOf("dropcache_ctl.sh", "dropcache_body.sh", "dropcache_tuning.sh"),
    userFiles = listOf("dropcache.conf", "dropcache_status.txt", "dropcache_report.txt", "dropcache_apps.txt"),
    status = StatusSpec("dropcache_status.txt", StatusFormat.AYNRAMSCRIPT),
    config = ConfigSpec("dropcache.conf", example = "dropcache.conf.example"),
    reportFile = "dropcache_report.txt",
    appsListFile = "dropcache_apps.txt",
    windowFile = "dropcache_picker.dex",
    runtime = RuntimeSpec(
        dir = "/data/local/tmp",
        pidFile = "dropcache.lock/pid",
        cmdlineMatch = "dropcache_body",
        modeFile = "dropcache.mode",
        logFile = "dropcache_log.txt",
        bootHook = "/data/boot_start.sh",
        bootMatch = "dropcache_body",
        fingerprintFiles = listOf("dropcache_body.sh", "dropcache_tuning.sh"),
        version = KeyedValue("dropcache_body.sh", "VERSION"),
        variant = KeyedValue("dropcache_tuning.sh", "TUNING"),
    ),
)
