package jr.brian.thorsm.data.script

import jr.brian.thorsm.data.profile.RuntimeSpec
import jr.brian.thorsm.data.root.RootCommands

/**
 * One reading of a running script's process tree: the process its pid file names (when its command line is the
 * script) and every process below it, e.g. the tar and gzip of a SaveScript backup.
 */
data class ProcessSample(
    val pid: Int?,
    val running: Boolean,
    /** CPU cores the device has; 1 when it couldn't be read. */
    val cpus: Int,
    /** Clock ticks per second the CPU times are counted in (`getconf CLK_TCK`); [DEFAULT_CLOCK_TICKS] when unknown. */
    val clockTicks: Int,
    /** Seconds since the device booted (/proc/uptime), the clock the CPU % is worked out against; null when unread. */
    val uptimeSeconds: Double?,
    /**
     * CPU time of the tree in clock ticks: user and system time of each process plus that of the children it already
     * waited for, so a backup's time stays counted after its tar exits. Null when the script isn't running.
     */
    val cpuTicks: Long?,
    /** Resident memory of the tree (the sum of each process's VmRSS), in kB; null when the script isn't running. */
    val rssKb: Long?,
    /** Processes in the tree, the script's own included. */
    val processes: Int,
) {
    companion object {
        /** USER_HZ on every Android kernel; used when `getconf CLK_TCK` prints nothing. */
        const val DEFAULT_CLOCK_TICKS = 100
    }
}

/**
 * The root shell probe behind [ProcessSample]. It only reads /proc and the pid file, and prints one `|`-separated
 * line (PServerBinder returns only the first line). The tree is found with one awk pass over every /proc/<pid>/stat:
 * the script's pid, then every process whose parent is already in the tree, until none is added.
 */
object ProcessStatsProbe {
    /**
     * After the `(comm)` field of /proc/<pid>/stat (which may hold spaces) is cut off, ppid is field 2 and utime,
     * stime, cutime and cstime are fields 12 to 15. Prints the ticks, the process count and the pids.
     */
    private const val TREE_AWK = "{ s=\$0; sub(/^.*\\) /, \"\", s); split(s, f, \" \"); pp[\$1]=f[2]; t[\$1]=f[12]+f[13]+f[14]+f[15] } " +
        "END { if (root in t) tree[root]=1; do { c=0; for (i in pp) if (!(i in tree) && (pp[i] in tree)) { tree[i]=1; c=1 } } while (c); " +
        "n=0; sum=0; l=\"\"; for (i in tree) { n++; sum+=t[i]; l=l\" \"i }; printf \"%.0f %d%s\", sum, n, l }"

    private const val RSS_AWK = "/^VmRSS:/ { k+=\$2 } END { printf \"%.0f\", k }"

    /** The probe for [runtime]; empty fields when the profile has no pid file or command line match. */
    fun command(runtime: RuntimeSpec): String {
        val pidFile = runtime.pidFile
        val match = runtime.cmdlineMatch
        if (pidFile == null || match == null) return "echo \"pid=|running=|cpus=$CPUS|hz=$HZ|uptime=$UPTIME\""
        return buildString {
            append("p=$(cat ${runtime.path(pidFile)} 2>/dev/null); ")
            // grep -c prints 1 when the pid's command line is the script, 0 (or nothing) otherwise.
            append("r=$(grep -c $match /proc/\$p/cmdline 2>/dev/null); t=; n=0; k=; ")
            append("if [ \"\${r:-0}\" -gt 0 ] 2>/dev/null; then ")
            append("set -- $(cat /proc/[0-9]*/stat 2>/dev/null | awk -v root=\"\$p\" '$TREE_AWK'); ")
            append("t=\$1; n=\$2; shift 2; ")
            append("k=$(for i in \"\$@\"; do cat /proc/\$i/status 2>/dev/null; done | awk '$RSS_AWK'); fi; ")
            append("echo \"pid=\$p|running=\$r|cpus=$CPUS|hz=$HZ|uptime=$UPTIME|ticks=\$t|procs=\$n|rss=\$k\"")
        }
    }

    /** nproc, else the processor lines of /proc/cpuinfo (an arm64 kernel lists one per core). */
    private const val CPUS = "$( (nproc || grep -c ^processor /proc/cpuinfo) 2>/dev/null)"
    private const val HZ = "$(getconf CLK_TCK 2>/dev/null)"
    private const val UPTIME = "$(cut -d' ' -f1 /proc/uptime 2>/dev/null)"

    /** Reads [command]'s output. Fields that are missing or not numbers count as unknown. */
    fun parse(output: String): ProcessSample {
        val values = output.trim().split('|')
            .mapNotNull { field -> field.trim().split('=', limit = 2).takeIf { it.size == 2 } }
            .associate { (k, v) -> k to v.trim() }
        fun value(key: String) = values[key]?.ifEmpty { null }
        val pid = value("pid")?.toIntOrNull()
        val running = pid != null && (value("running")?.toIntOrNull() ?: 0) > 0
        val processes = value("procs")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        return ProcessSample(
            pid = pid,
            running = running,
            cpus = value("cpus")?.toIntOrNull()?.takeIf { it > 0 } ?: 1,
            clockTicks = value("hz")?.toIntOrNull()?.takeIf { it > 0 } ?: ProcessSample.DEFAULT_CLOCK_TICKS,
            uptimeSeconds = value("uptime")?.toDoubleOrNull()?.takeIf { it >= 0 },
            // A tree that wasn't found (the script exited between the pid check and the read) has nothing to count.
            cpuTicks = value("ticks")?.toLongOrNull()?.takeIf { running && processes > 0 && it >= 0 },
            rssKb = value("rss")?.toLongOrNull()?.takeIf { running && processes > 0 && it >= 0 },
            processes = processes,
        )
    }
}

/** Reads a script's [ProcessSample] through root; a failure when root can't be reached. */
class ProcessStatsReader(private val root: RootCommands, runtime: RuntimeSpec) {
    private val command = ProcessStatsProbe.command(runtime)

    suspend fun read(): Result<ProcessSample> = root.exec(command).map(ProcessStatsProbe::parse)
}
