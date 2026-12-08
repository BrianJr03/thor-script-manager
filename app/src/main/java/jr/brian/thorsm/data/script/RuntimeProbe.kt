package jr.brian.thorsm.data.script

/**
 * What is installed in and running from /data/local/tmp, read in one root shell call. Each field is null when the
 * script never ran (no files) or root was not reachable.
 */
data class RuntimeProbe(
    val version: String?,
    val tuning: String?,
    val pid: Int?,
    val running: Boolean,
    /** `plus` or `basic`, from dropcache.mode (the last start). */
    val mode: String?,
    val autostart: Boolean,
    val bodyMd5: String?,
    val tuningMd5: String?,
) {
    companion object {
        /**
         * One `echo` that prints all fields on a single `|`-separated line (PServerBinder returns only the first line).
         * Reads only; changes nothing.
         */
        val COMMAND: String = buildString {
            val pid = "$(cat ${ScriptFiles.RUN_LOCK_PID} 2>/dev/null)"
            append("echo \"")
            append("version=$(grep -m1 '^VERSION=' ${ScriptFiles.RUN_BODY} 2>/dev/null | cut -d= -f2)|")
            append("tuning=$(grep -m1 '^TUNING=' ${ScriptFiles.RUN_TUNING} 2>/dev/null | cut -d= -f2)|")
            append("pid=$pid|")
            // grep -c prints 1 when the pid's command line is the script, 0 (or nothing) otherwise.
            append("running=$(grep -c dropcache_body /proc/$pid/cmdline 2>/dev/null)|")
            append("mode=$(cat ${ScriptFiles.RUN_MODE} 2>/dev/null)|")
            append("autostart=$(grep -c dropcache_body ${ScriptFiles.BOOT_FILE} 2>/dev/null)|")
            append("body_md5=$(md5sum ${ScriptFiles.RUN_BODY} 2>/dev/null | cut -c1-32)|")
            append("tuning_md5=$(md5sum ${ScriptFiles.RUN_TUNING} 2>/dev/null | cut -c1-32)")
            append("\"")
        }

        fun parse(output: String): RuntimeProbe {
            val values = output.split('\n', '|')
                .mapNotNull { line -> line.trim().split('=', limit = 2).takeIf { it.size == 2 } }
                .associate { (k, v) -> k to v.trim().trim('"', '\'') }
            fun value(key: String) = values[key]?.ifEmpty { null }
            return RuntimeProbe(
                version = value("version"),
                tuning = value("tuning"),
                pid = value("pid")?.toIntOrNull(),
                running = (value("running")?.toIntOrNull() ?: 0) > 0 && value("pid") != null,
                mode = value("mode"),
                autostart = (value("autostart")?.toIntOrNull() ?: 0) > 0,
                bodyMd5 = value("body_md5"),
                tuningMd5 = value("tuning_md5"),
            )
        }
    }
}
