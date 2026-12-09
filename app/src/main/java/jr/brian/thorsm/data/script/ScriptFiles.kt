package jr.brian.thorsm.data.script

import jr.brian.thorsm.data.profile.AynRamScriptProfile

/**
 * AynRamScript's file names and fixed paths, read from [AynRamScriptProfile]. Kept as named values for the commands and
 * screens that still speak AynRamScript; new code reads the profile.
 */
object ScriptFiles {
    private val profile = AynRamScriptProfile
    private val runtime = profile.runtime

    /** The folder inside every release zip. */
    val ZIP_ROOT: String = profile.zipRoot

    val CTL: String = profile.entry
    val BODY: String = runtime.fingerprintFiles[0]
    val TUNING: String = runtime.fingerprintFiles[1]
    val CONF: String = requireNotNull(profile.config).file
    val CONF_EXAMPLE: String = requireNotNull(profile.config?.example)
    val STATUS: String = profile.status.file
    val REPORT: String = requireNotNull(profile.reportFile)
    val APPS: String = requireNotNull(profile.appsListFile)

    /** AynRamScript's own app window (8.5 and later). While it is shipped, `start` opens it and waits for it. */
    val PICKER: String = requireNotNull(profile.windowFile)

    val RUN_PLUS: String = profile.launchers[0]
    val RUN: String = profile.launchers[1]
    val RUN_BASIC: String = profile.launchers[2]
    val STOP: String = profile.launchers[3]
    val REPORT_LAUNCHER: String = profile.launchers[4]
    val APPS_LAUNCHER: String = profile.launchers[5]
    val AUTOSTART_ON: String = profile.launchers[6]
    val AUTOSTART_OFF: String = profile.launchers[7]
    val UNINSTALL: String = profile.launchers[8]

    /** The 2-line launchers the user picks in Run script as Root. The only files the installer rewrites. */
    val LAUNCHERS: List<String> = profile.launchers

    /** The script itself. Never modified. */
    val UNTOUCHED: Set<String> = profile.scriptFiles.toSet()

    /** Files that belong to the user, kept when a version is reinstalled. */
    val USER_FILES: Set<String> = profile.userFiles.toSet()

    // The running copy (root only).
    val RUN_DIR: String = runtime.dir
    val RUN_BODY: String = runtime.path(BODY)
    val RUN_TUNING: String = runtime.path(TUNING)
    val RUN_LOG: String = runtime.path(requireNotNull(runtime.logFile))
    val RUN_LOCK_PID: String = runtime.path(requireNotNull(runtime.pidFile))
    val RUN_MODE: String = runtime.path(requireNotNull(runtime.modeFile))
    val BOOT_FILE: String = requireNotNull(runtime.bootHook)
}
