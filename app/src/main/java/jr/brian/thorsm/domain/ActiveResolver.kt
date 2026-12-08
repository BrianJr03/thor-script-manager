package jr.brian.thorsm.domain

import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.ScriptCommand
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.data.script.StatusFile
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** One installed version folder, e.g. `8.3-16gb`. */
data class InstalledVersion(
    val folderName: String,
    val tag: String,
    val pkg: ScriptPackage?,
    /** The folder as the root shell sees it (`/sdcard/Download/AynRamScript/8.3-16gb`). */
    val shellPath: String,
    val status: StatusFile?,
    val bodyMd5: String?,
    val tuningMd5: String?,
    val hasConf: Boolean,
    val installedAtMillis: Long,
) {
    companion object {
        /** `8.3-16gb` → (`8.3`, 16gb). The tag is everything before the last `-`. */
        fun splitFolderName(name: String): Pair<String, ScriptPackage?> {
            val cut = name.lastIndexOf('-')
            if (cut <= 0) return name to null
            return name.substring(0, cut) to ScriptPackage.fromKey(name.substring(cut + 1))
        }

        fun folderName(tag: String, pkg: ScriptPackage): String = "$tag-${pkg.key}"
    }
}

/** A command the app ran (or saw run through Run script as Root), kept in DataStore. */
data class RunRecord(val folderName: String, val command: ScriptCommand, val timeMillis: Long, val viaRoot: Boolean)

/** How [ActiveState.activeFolder] was found. */
enum class ActiveSource {
    /** The files in /data/local/tmp match this folder (root). */
    RUNNING_COPY,
    /** No root answer: the most recent start in the status files and the app's history. */
    LAST_START,
    NONE,
}

data class ActiveState(
    val activeFolder: String?,
    val activeSource: ActiveSource,
    val lastRanFolder: String?,
    val lastRanAt: LocalDateTime?,
    /** null when it cannot be known (no root). */
    val running: Boolean?,
    val pid: Int?,
    val mode: String?,
    val autostart: Boolean?,
    val installedVersion: String?,
    val installedTuning: String?,
)

/**
 * Decides which version is active and which ran last, from (a) each folder's dropcache_status.txt, (b) what is installed
 * in /data/local/tmp, (c) whether that copy is running, and (d) the app's own run history.
 */
class ActiveResolver(private val zone: ZoneId = ZoneId.systemDefault()) {
    private companion object {
        const val MODE_PLUS = "plus"
        const val MODE_BASIC = "basic"
    }

    fun resolve(versions: List<InstalledVersion>, probe: RuntimeProbe?, history: List<RunRecord>): ActiveState {
        val lastStarts = versions.associate { it.folderName to lastStart(it, history) }
        val lastRan = lastStarts.entries.filter { it.value != null }.maxByOrNull { it.value!! }

        val fromProbe = probe?.let { matchRunningCopy(versions, it, lastStarts) }
        val active = when {
            fromProbe != null -> fromProbe to ActiveSource.RUNNING_COPY
            // Root answered and nothing is installed in /data/local/tmp: nothing is active.
            probe != null && probe.version == null -> null to ActiveSource.NONE
            lastRan != null -> lastRan.key to ActiveSource.LAST_START
            else -> null to ActiveSource.NONE
        }
        val activeStatus = versions.firstOrNull { it.folderName == active.first }?.status
        return ActiveState(
            activeFolder = active.first,
            activeSource = active.second,
            lastRanFolder = lastRan?.key,
            lastRanAt = lastRan?.value,
            running = probe?.running,
            pid = probe?.pid?.takeIf { probe.running },
            mode = probe?.mode ?: activeStatus?.mode ?: lastStartMode(active.first, history),
            autostart = probe?.autostart ?: activeStatus?.autostart,
            installedVersion = probe?.version,
            installedTuning = probe?.tuning,
        )
    }

    /** `plus` or `basic` from the app's last start of [folder], for when neither root nor the status file says. */
    private fun lastStartMode(folder: String?, history: List<RunRecord>): String? =
        history.lastOrNull { it.folderName == folder && it.command.isStart }?.let {
            if (it.command == ScriptCommand.START_PLUS) MODE_PLUS else MODE_BASIC
        }

    /** The latest start of [version]: a `running` status line, or a start in the history. */
    fun lastStart(version: InstalledVersion, history: List<RunRecord>): LocalDateTime? {
        val fromStatus = version.status?.takeIf { it.isRunningState }?.time
        val fromHistory = history
            .filter { it.folderName == version.folderName && it.command.isStart }
            .maxOfOrNull { it.timeMillis }
            ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
        return listOfNotNull(fromStatus, fromHistory).maxOrNull()
    }

    private fun matchRunningCopy(
        versions: List<InstalledVersion>,
        probe: RuntimeProbe,
        lastStarts: Map<String, LocalDateTime?>,
    ): String? {
        val byHash = if (probe.bodyMd5 != null && probe.tuningMd5 != null) {
            versions.filter { it.bodyMd5 == probe.bodyMd5 && it.tuningMd5 == probe.tuningMd5 }
        } else {
            emptyList()
        }
        val candidates = byHash.ifEmpty {
            val version = probe.version ?: return null
            versions.filter { it.tag == version && (probe.tuning == null || it.pkg?.key == probe.tuning) }
        }
        return candidates.maxByOrNull { lastStarts[it.folderName] ?: LocalDateTime.MIN }?.folderName
    }
}
