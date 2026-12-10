package jr.brian.thorsm.domain

import jr.brian.thorsm.data.github.AppVersion
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.CommandKind
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile

/**
 * [folder] is installed but isn't the version the system runs. Installing only unpacks a folder: the copy in the
 * runtime folder (and the boot hook) stays the old one until [folder] is started.
 */
data class NotRunningYet(
    val folder: String,
    /** [folder]'s release tag: what Hide remembers, so a newer version brings the notice back. */
    val tag: String,
    /** The active version, which stays until [folder] starts; null when nothing is active. */
    val activeFolder: String?,
    /** The active version runs, or root can't tell; false when it is known to be stopped. */
    val activeRuns: Boolean,
    /**
     * What starts [folder]: the profile's first start. Run through the control intents, a start runs in the Start mode
     * from Settings ([StartModes.resolve]), so this only says that the profile has one.
     */
    val start: ScriptCommandSpec,
) {
    /** Another version keeps running until [folder] starts, so the message names it. */
    val keepsOldRunning: Boolean get() = activeFolder != null && activeRuns
}

/** When to say an installed version isn't running yet and offer to start it, for every script. */
object StartNewVersion {
    /** After installing [folder] (release [tag]): null when it is the active version already, or [profile] has no start. */
    fun afterInstall(folder: String, tag: String, active: ActiveState, profile: ScriptProfile): NotRunningYet? {
        if (folder == active.activeFolder) return null
        val start = profile.firstCommand(CommandKind.START) ?: return null
        return NotRunningYet(folder, tag, active.activeFolder, activeRuns(active), start)
    }

    /**
     * The newest installed version newer than the active one, for the notice on Active and Browse. Null when nothing is
     * active, nothing installed is newer, or [profile] has no start. Tags compare the way Browse compares them (8.10
     * after 8.9, v0.10.0 after v0.9.0, a `-beta` suffix ignored), and like Browse's update badge a pre-release
     * ([prereleaseTags], from GitHub's flag) never counts. Of several folders with the newest tag, the one with the
     * active version's package wins, then the one installed last.
     *
     * [hiddenTag] is the version whose notice the user hid: only a version newer than it brings the notice back.
     */
    fun newerInstalledThanActive(
        versions: List<InstalledVersion>,
        active: ActiveState,
        profile: ScriptProfile,
        prereleaseTags: Set<String> = emptySet(),
        hiddenTag: String? = null,
    ): NotRunningYet? {
        val current = versions.firstOrNull { it.folderName == active.activeFolder } ?: return null
        val start = profile.firstCommand(CommandKind.START) ?: return null
        val newest = versions
            .filter { it.tag !in prereleaseTags && AppVersion.isNewer(it.tag, current.tag) }
            .filter { hiddenTag == null || AppVersion.isNewer(it.tag, hiddenTag) }
            .maxWithOrNull(
                compareBy<InstalledVersion, String>(byVersion) { it.tag }
                    .thenBy { it.pkg == current.pkg }
                    .thenBy { it.installedAtMillis },
            ) ?: return null
        return NotRunningYet(newest.folderName, newest.tag, current.folderName, activeRuns(active), start)
    }

    /** The tags GitHub marks as pre-releases in [releases]. */
    fun prereleaseTags(releases: List<Release>): Set<String> = releases.filter { it.prerelease }.mapTo(mutableSetOf()) { it.tag }

    private fun activeRuns(active: ActiveState): Boolean = active.running != false

    private val byVersion = Comparator<String> { a, b -> AppVersion.compare(a, b) }
}
