package jr.brian.thorsm.data.script

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.KeyedValue
import jr.brian.thorsm.data.profile.RuntimeSpec

/**
 * What is installed in and running from the profile's runtime folder (/data/local/tmp), read in one root shell call.
 * Each field is null when the script never ran (no files) or root was not reachable.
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
        /** The probe for AynRamScript. */
        val COMMAND: String = command(AynRamScriptProfile.runtime)

        /**
         * One `echo` that prints all fields on a single `|`-separated line (PServerBinder returns only the first line).
         * Reads only; changes nothing. The two MD5s are of [RuntimeSpec.fingerprintFiles] in order.
         */
        fun command(runtime: RuntimeSpec): String = buildString {
            val pid = "$(cat ${runtime.path(requireNotNull(runtime.pidFile))} 2>/dev/null)"
            val (first, second) = runtime.fingerprintFiles
            append("echo \"")
            append("version=${keyedValue(runtime, runtime.version)}|")
            append("tuning=${keyedValue(runtime, runtime.variant)}|")
            append("pid=$pid|")
            // grep -c prints 1 when the pid's command line is the script, 0 (or nothing) otherwise.
            append("running=$(grep -c ${requireNotNull(runtime.cmdlineMatch)} /proc/$pid/cmdline 2>/dev/null)|")
            append("mode=$(cat ${runtime.path(requireNotNull(runtime.modeFile))} 2>/dev/null)|")
            append("autostart=$(grep -c ${requireNotNull(runtime.bootMatch)} ${requireNotNull(runtime.bootHook)} 2>/dev/null)|")
            append("body_md5=$(md5sum ${runtime.path(first)} 2>/dev/null | cut -c1-32)|")
            append("tuning_md5=$(md5sum ${runtime.path(second)} 2>/dev/null | cut -c1-32)")
            append("\"")
        }

        private fun keyedValue(runtime: RuntimeSpec, value: KeyedValue?): String =
            if (value == null) "" else "$(grep -m1 '^${value.key}=' ${runtime.path(value.file)} 2>/dev/null | cut -d= -f2)"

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
