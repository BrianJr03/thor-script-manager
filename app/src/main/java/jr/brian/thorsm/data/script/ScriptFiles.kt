package jr.brian.thorsm.data.script

/** File names and fixed paths used by AynRamScript (see dropcache_ctl.sh). */
object ScriptFiles {
    /** The folder inside every release zip. */
    const val ZIP_ROOT = "AYNRAMSCRIPT/"

    const val CTL = "dropcache_ctl.sh"
    const val BODY = "dropcache_body.sh"
    const val TUNING = "dropcache_tuning.sh"
    const val CONF = "dropcache.conf"
    const val CONF_EXAMPLE = "dropcache.conf.example"
    const val STATUS = "dropcache_status.txt"
    const val REPORT = "dropcache_report.txt"
    const val APPS = "dropcache_apps.txt"

    /** AynRamScript's own app window (8.5 and later). While it is shipped, `start` opens it and waits for it. */
    const val PICKER = "dropcache_picker.dex"

    const val RUN_PLUS = "dropcache_run_plus.sh"
    const val RUN = "dropcache_run.sh"
    const val RUN_BASIC = "dropcache_run_basic.sh"
    const val STOP = "dropcache_stop.sh"
    const val REPORT_LAUNCHER = "dropcache_report.sh"
    const val APPS_LAUNCHER = "dropcache_apps.sh"
    const val AUTOSTART_ON = "dropcache_autostart_on.sh"
    const val AUTOSTART_OFF = "dropcache_autostart_off.sh"
    const val UNINSTALL = "dropcache_uninstall.sh"

    /**
     * The 2-line launchers the user picks in Run script as Root. The only files the installer rewrites. Up to 8.5 a
     * release ships all but [RUN_BASIC]; 8.6 ships [RUN_PLUS], [RUN_BASIC], [STOP], [REPORT_LAUNCHER] and [UNINSTALL].
     */
    val LAUNCHERS = listOf(
        RUN_PLUS, RUN, RUN_BASIC, STOP, REPORT_LAUNCHER, APPS_LAUNCHER, AUTOSTART_ON, AUTOSTART_OFF, UNINSTALL,
    )

    /** The script itself. Never modified. */
    val UNTOUCHED = setOf(CTL, BODY, TUNING)

    /** Files that belong to the user, kept when a version is reinstalled. */
    val USER_FILES = setOf(CONF, STATUS, REPORT, APPS)

    // The running copy (root only).
    const val RUN_DIR = "/data/local/tmp"
    const val RUN_BODY = "$RUN_DIR/$BODY"
    const val RUN_TUNING = "$RUN_DIR/$TUNING"
    const val RUN_LOG = "$RUN_DIR/dropcache_log.txt"
    const val RUN_LOCK_PID = "$RUN_DIR/dropcache.lock/pid"
    const val RUN_MODE = "$RUN_DIR/dropcache.mode"
    const val BOOT_FILE = "/data/boot_start.sh"
}
