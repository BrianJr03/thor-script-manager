package jr.brian.thorsm.domain

import jr.brian.thorsm.core.StoragePaths
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.script.ReleasePackage
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.data.script.releasePackage
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** One installed version folder, e.g. `8.3-16gb`, or `0.1.0` for a profile without variants. */
data class InstalledVersion(
    val folderName: String,
    val tag: String,
    val pkg: ReleasePackage?,
    /** The folder as the root shell sees it (`/sdcard/Download/AynRamScript/8.3-16gb`). */
    val shellPath: String,
    val status: StatusFile?,
    /** MD5s of the profile's fingerprint files in this folder, in their order; null for a missing file. */
    val fingerprints: List<String?>,
    val hasConf: Boolean,
    val installedAtMillis: Long,
    /**
     * The version the folder was installed as, when the script since updated it from its own menu and ThorSM accepted
     * the new files; [tag] is then the version they are now. Null otherwise.
     */
    val updatedFrom: String? = null,
) {
    /** The folder a fresh install of this version and package would get: [folderName] unless it was updated in place. */
    val releaseName: String
        get() = if (updatedFrom != null && pkg != null) folderName(tag, pkg) else folderName

    companion object {
        /**
         * `8.3-16gb` → (`8.3`, 16gb): the tag is everything before the last `-`. A profile without variants names its
         * folders by the tag alone, so the whole name is the tag.
         */
        fun splitFolderName(name: String, profile: ScriptProfile = AynRamScriptProfile): Pair<String, ReleasePackage?> {
            if (profile.variants.isEmpty()) return name to profile.releasePackage(null)
            val cut = name.lastIndexOf('-')
            if (cut <= 0) return name to null
            return name.substring(0, cut) to profile.releasePackage(name.substring(cut + 1))
        }

        /** `8.3` and 16gb → `8.3-16gb`; a package without a key (no variants) → the tag alone. */
        fun folderName(tag: String, pkg: ReleasePackage): String = pkg.key?.let { "$tag-$it" } ?: tag
    }
}

/** A command the app ran (or saw run through Run script as Root), kept in DataStore. */
data class RunRecord(val folderName: String, val command: ScriptCommandSpec, val timeMillis: Long, val viaRoot: Boolean)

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
    /** The active folder's status file says its last command was a start that came up. */
    val statusRunning: Boolean = false,
) {
    /** Running, stopped, or stopped unexpectedly; null while it cannot be known. */
    val runState: RunState? get() = RunState.of(running, statusRunning)

    /** The status file says it runs but its process is gone: it was killed (a root service restart, say), not stopped. */
    val stoppedUnexpectedly: Boolean get() = runState == RunState.STOPPED_UNEXPECTEDLY
}

/**
 * Decides which version is active and which ran last, from (a) each folder's dropcache_status.txt, (b) what is installed
 * in /data/local/tmp, (c) whether that copy is running, and (d) the app's own run history.
 */
class ActiveResolver(private val zone: ZoneId = ZoneId.systemDefault()) {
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
            statusRunning = activeStatus?.isRunningState == true,
        )
    }

    /** `plus` or `basic` from the app's last start of [folder], for when neither root nor the status file says. */
    private fun lastStartMode(folder: String?, history: List<RunRecord>): String? =
        history.lastOrNull { it.folderName == folder && it.command.isStart }?.command?.mode

    /** The latest start of [version]: a `running` status line, or a start in the history. */
    fun lastStart(version: InstalledVersion, history: List<RunRecord>): LocalDateTime? {
        val fromStatus = version.status?.takeIf { it.isRunningState }?.time
        val fromHistory = history
            .filter { it.folderName == version.folderName && it.command.isStart }
            .maxOfOrNull { it.timeMillis }
            ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
        return listOfNotNull(fromStatus, fromHistory).maxOrNull()
    }

    /**
     * The folder the installed copy came from ([RuntimeProbe.folder]) when it holds the installed version; otherwise,
     * of the folders whose files match it (or else of its version), the one started last.
     */
    private fun matchRunningCopy(
        versions: List<InstalledVersion>,
        probe: RuntimeProbe,
        lastStarts: Map<String, LocalDateTime?>,
    ): String? {
        val fingerprints = probe.fingerprints
        val byHash = if (fingerprints.isNotEmpty() && fingerprints.none { it == null }) {
            versions.filter { it.fingerprints == fingerprints }
        } else {
            emptyList()
        }
        val version = probe.version
        // SaveScript tags its releases `v0.1.0` for VERSION=0.1.0; AynRamScript's tags are the VERSION itself.
        val byVersion = if (version == null) {
            emptyList()
        } else {
            versions.filter { (it.tag == version || it.tag == "$TAG_PREFIX$version") && (probe.tuning == null || it.pkg?.key == probe.tuning) }
        }
        val named = probe.folder?.let { folder -> versions.firstOrNull { StoragePaths.sameFolder(it.shellPath, folder) } }
        if (named != null && (named in byHash || named in byVersion)) return named.folderName
        val candidates = byHash.ifEmpty { if (version == null) return null else byVersion }
        return candidates.maxByOrNull { lastStarts[it.folderName] ?: LocalDateTime.MIN }?.folderName
    }

    private companion object {
        const val TAG_PREFIX = "v"
    }
}
