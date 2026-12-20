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
    /** MD5s of the runtime copies of [RuntimeSpec.fingerprintFiles], in their order; null for a missing file. */
    val fingerprints: List<String?>,
    /** The version folder the installed copy came from ([RuntimeSpec.folderFile]), as the script wrote it. */
    val folder: String? = null,
) {
    companion object {
        /**
         * The first two fingerprints keep the field names the probe has always printed (AynRamScript's body and
         * tuning); later ones are `md5_<index>`. Declared before [COMMAND], which uses them.
         */
        private val LEGACY_FINGERPRINT_KEYS = listOf("body_md5", "tuning_md5")
        private const val FINGERPRINT_KEY_PREFIX = "md5_"
        private const val FOLDER_KEY = "folder"

        /** The probe for AynRamScript. */
        val COMMAND: String = command(AynRamScriptProfile.runtime)

        /** The probe field for fingerprint [index]. */
        fun fingerprintKey(index: Int): String = LEGACY_FINGERPRINT_KEYS.getOrNull(index) ?: "$FINGERPRINT_KEY_PREFIX$index"

        /**
         * One `echo` that prints all fields on a single `|`-separated line (PServerBinder returns only the first line).
         * Reads only; changes nothing. There is one MD5 field per [RuntimeSpec.fingerprintFiles] entry. A field the
         * profile has no file or match for prints empty, which [parse] reads as unknown.
         */
        fun command(runtime: RuntimeSpec): String = buildString {
            append("echo \"")
            append("version=${keyedValue(runtime, runtime.version)}|")
            append("tuning=${keyedValue(runtime, runtime.variant)}|")
            append("${pidAndRunning(runtime)}|")
            append("mode=${runtime.modeFile?.let { "$(cat ${runtime.path(it)} 2>/dev/null)" }.orEmpty()}|")
            append("autostart=${bootCount(runtime)}")
            runtime.fingerprintFiles.forEachIndexed { index, file -> append("|${fingerprintKey(index)}=${md5(runtime, file)}") }
            runtime.folderFile?.let { append("|$FOLDER_KEY=$(head -n 1 ${runtime.path(it)} 2>/dev/null)") }
            append("\"")
        }

        /**
         * Only whether the script runs: its pid and that pid's command line, without the files [command] reads and
         * hashes. For a quick look at a script that isn't on screen; [parse] reads it into [RuntimeProbe.running].
         */
        fun runningCommand(runtime: RuntimeSpec): String = "echo \"${pidAndRunning(runtime)}\""

        private fun pidAndRunning(runtime: RuntimeSpec): String {
            val pid = runtime.pidFile?.let { "$(cat ${runtime.path(it)} 2>/dev/null)" }
            val match = runtime.cmdlineMatch
            // grep -c prints 1 when the pid's command line is the script, 0 (or nothing) otherwise.
            val running = if (pid != null && match != null) "$(grep -c $match /proc/$pid/cmdline 2>/dev/null)" else ""
            return "pid=${pid.orEmpty()}|running=$running"
        }

        private fun bootCount(runtime: RuntimeSpec): String {
            val match = runtime.bootMatch ?: return ""
            val hook = runtime.bootHook ?: return ""
            return "$(grep -c $match $hook 2>/dev/null)"
        }

        private fun md5(runtime: RuntimeSpec, file: String): String = "$(md5sum ${runtime.path(file)} 2>/dev/null | cut -c1-32)"

        private fun keyedValue(runtime: RuntimeSpec, value: KeyedValue?): String =
            if (value == null) "" else "$(grep -m1 '^${value.key}=' ${runtime.path(value.file)} 2>/dev/null | cut -d= -f2)"

        /** Reads [command]'s output; [fingerprintCount] is the profile's number of fingerprint files. */
        fun parse(output: String, fingerprintCount: Int = AynRamScriptProfile.runtime.fingerprintFiles.size): RuntimeProbe {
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
                fingerprints = List(fingerprintCount) { value(fingerprintKey(it)) },
                folder = value(FOLDER_KEY),
            )
        }
    }
}
