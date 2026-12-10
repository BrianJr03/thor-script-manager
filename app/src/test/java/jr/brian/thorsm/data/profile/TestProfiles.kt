package jr.brian.thorsm.data.profile

/** Made-up profiles for tests: nothing ships with them. */
object TestProfiles {
    val OTHER_START = ScriptCommandSpec("START", "start", listOf("other_run.sh"), CommandKind.START)
    val OTHER_STOP = ScriptCommandSpec("STOP", "stop", listOf("other_stop.sh"), CommandKind.STOP)

    /** A second script with its own folders, files and runtime paths. */
    val OTHER = AynRamScriptProfile.copy(
        id = "otherscript",
        name = "OtherScript",
        repo = "someone/other-script",
        assetPattern = "OtherScript-{variant}.zip",
        zipRoot = "OTHERSCRIPT/",
        installDir = "OtherScript",
        legacyFolder = null,
        variants = listOf(ScriptVariant("all", "All", match = null)),
        autoVariant = "all",
        entry = "other_ctl.sh",
        launchers = listOf("other_run.sh", "other_stop.sh"),
        scriptFiles = listOf("other_ctl.sh", "other_body.sh", "other_tuning.sh"),
        userFiles = listOf("other.conf", "other_status.txt"),
        status = StatusSpec("other_status.txt", StatusFormat.AYNRAMSCRIPT),
        config = ConfigSpec("other.conf", example = null),
        reportFile = null,
        appsListFile = null,
        windowFile = null,
        windowSkip = null,
        notification = null,
        runtime = RuntimeSpec(
            dir = "/data/local/tmp/otherscript",
            pidFile = "lock/pid",
            cmdlineMatch = "other_body",
            modeFile = null,
            logFile = "other_log.txt",
            logFormat = null,
            bootHook = "/data/boot_start.sh",
            bootMatch = "other_body",
            fingerprintFiles = listOf("other_body.sh", "other_tuning.sh"),
            version = KeyedValue("other_body.sh", "VERSION"),
            variant = null,
        ),
        commands = listOf(OTHER_START, OTHER_STOP),
    )
}
