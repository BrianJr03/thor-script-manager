package jr.brian.thorsm.data.script

/** A dropcache_ctl.sh command. [args] go after the script path; [launcher] is the file to pick without root. */
enum class ScriptCommand(val args: String, val launcher: String) {
    START_PLUS("start plus", ScriptFiles.RUN_PLUS),
    START("start", ScriptFiles.RUN),
    STOP("stop", ScriptFiles.STOP),
    REPORT("report", ScriptFiles.REPORT_LAUNCHER),
    APPS("apps", ScriptFiles.APPS_LAUNCHER),
    AUTOSTART_ON("autostart on", ScriptFiles.AUTOSTART_ON),
    AUTOSTART_OFF("autostart off", ScriptFiles.AUTOSTART_OFF),
    UNINSTALL("uninstall", ScriptFiles.UNINSTALL);

    val isStart: Boolean get() = this == START_PLUS || this == START

    /** The shell line that runs this command for the version in [shellFolder]. */
    fun shellLine(shellFolder: String): String = "sh '$shellFolder/${ScriptFiles.CTL}' $args"
}
