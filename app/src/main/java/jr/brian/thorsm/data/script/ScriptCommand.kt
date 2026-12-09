package jr.brian.thorsm.data.script

import jr.brian.thorsm.core.ShellSafe

/**
 * A dropcache_ctl.sh command. [args] go after the script path; [launchers] are the files to pick without root, the
 * first one a version folder has wins (releases renamed and dropped some launchers over time).
 */
enum class ScriptCommand(val args: String, val launchers: List<String>) {
    START_PLUS("start plus", listOf(ScriptFiles.RUN_PLUS)),
    START("start", listOf(ScriptFiles.RUN_BASIC, ScriptFiles.RUN)),
    STOP("stop", listOf(ScriptFiles.STOP)),
    REPORT("report", listOf(ScriptFiles.REPORT_LAUNCHER)),
    APPS("apps", listOf(ScriptFiles.APPS_LAUNCHER)),
    AUTOSTART_ON("autostart on", listOf(ScriptFiles.AUTOSTART_ON)),
    AUTOSTART_OFF("autostart off", listOf(ScriptFiles.AUTOSTART_OFF)),
    UNINSTALL("uninstall", listOf(ScriptFiles.UNINSTALL));

    val isStart: Boolean get() = this == START_PLUS || this == START

    /** The shell line that runs this command for the version in [shellFolder]. */
    fun shellLine(shellFolder: String): String = "sh ${ShellSafe.quote("$shellFolder/${ScriptFiles.CTL}")} $args"

    /** [shellLine] in the background, so the root shell answers at once instead of waiting for the script. */
    fun detachedShellLine(shellFolder: String): String = "${shellLine(shellFolder)} > /dev/null 2>&1 &"

    /**
     * From 8.5, `start` opens AynRamScript's own window (watched apps, autostart) and waits up to 200 seconds for it,
     * whenever the version folder ships [ScriptFiles.PICKER]. Nothing in dropcache.conf or the arguments skips it.
     */
    fun opensWindow(folderHasPicker: Boolean): Boolean = isStart && folderHasPicker
}
