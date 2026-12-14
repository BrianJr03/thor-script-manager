package jr.brian.thorsm.ui.browse

import jr.brian.thorsm.data.ReleasesState
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.github.AppVersion
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.domain.NotRunningYet
import jr.brian.thorsm.domain.StartNewVersion

/** What Browse knows of a script's newest release. */
sealed interface LatestRelease {
    /** Not fetched yet, or fetching. */
    data object Checking : LatestRelease

    /** The last fetch failed. */
    data object Unreachable : LatestRelease

    /** The repo has no releases. */
    data object None : LatestRelease

    data class Found(val release: Release) : LatestRelease
}

/** One script's card in Browse. */
data class BrowseCard(
    val profileId: String,
    val name: String,
    /** GitHub `owner/name`. */
    val repo: String,
    /** The script the other sections and the control panel show. */
    val active: Boolean,
    /** Its folders and state have been read; until then nothing is known of what is installed or running. */
    val loaded: Boolean,
    /** The newest installed version's tag; null when nothing is installed. */
    val installedTag: String?,
    val latest: LatestRelease,
    /** A release newer than everything installed is out. Pre-releases never count. */
    val updateAvailable: Boolean,
    /** Whether it runs; null while that isn't known. */
    val running: Boolean?,
    /** Its status file says it runs, but its process is gone. */
    val stoppedUnexpectedly: Boolean = false,
    /** An installed version newer than the active one isn't running yet. */
    val notRunningYet: NotRunningYet? = null,
)

/** Builds Browse's cards from what each script's repositories hold. */
object BrowseCards {
    /** Browse's card order: the [registry]'s default script (SaveScript) first, then the others in registry order. */
    fun order(registry: ProfileRegistry): List<ScriptProfile> =
        listOf(registry.default) + registry.profiles.filter { it.id != registry.default.id }

    /** One card per profile, in [profiles] (registry) order. [hiddenTags]: each script's hidden "isn't running yet" tag. */
    fun of(
        profiles: List<ScriptProfile>,
        activeId: String,
        snapshots: Map<String, ScriptSnapshot>,
        releases: Map<String, ReleasesState>,
        hiddenTags: Map<String, String?> = emptyMap(),
    ): List<BrowseCard> = profiles.map { profile ->
        card(profile, profile.id == activeId, snapshots[profile.id], releases[profile.id] ?: ReleasesState(), hiddenTags[profile.id])
    }

    fun card(
        profile: ScriptProfile,
        active: Boolean,
        snapshot: ScriptSnapshot?,
        releases: ReleasesState,
        hiddenTag: String? = null,
    ): BrowseCard {
        val read = snapshot?.takeIf { it.loaded }
        val installedTags = read?.versions?.map { it.tag }.orEmpty()
        return BrowseCard(
            profileId = profile.id,
            name = profile.name,
            repo = profile.repo,
            active = active,
            loaded = read != null,
            installedTag = newestTag(installedTags),
            latest = latestOf(releases),
            updateAvailable = updateAvailable(installedTags, releases.releases),
            running = read?.active?.running,
            stoppedUnexpectedly = read?.active?.stoppedUnexpectedly == true,
            notRunningYet = read?.let {
                val prereleases = StartNewVersion.prereleaseTags(releases.releases)
                StartNewVersion.newerInstalledThanActive(it.versions, it.active, profile, prereleases, hiddenTag)
            },
        )
    }

    private fun latestOf(state: ReleasesState): LatestRelease {
        latest(state.releases)?.let { return LatestRelease.Found(it) }
        return when {
            state.loading -> LatestRelease.Checking
            state.error != null -> LatestRelease.Unreachable
            state.loaded -> LatestRelease.None
            else -> LatestRelease.Checking
        }
    }

    /** The newest release that isn't a pre-release; a pre-release only when there is nothing else. */
    fun latest(releases: List<Release>): Release? = releases.firstOrNull { !it.prerelease } ?: releases.firstOrNull()

    /** The newest of [tags]: 8.10 after 8.9, v0.10.0 after v0.9.0. */
    fun newestTag(tags: List<String>): String? = tags.maxWithOrNull { a, b -> AppVersion.compare(a, b) }

    /** Something is installed and the newest release that isn't a pre-release is newer than all of it. */
    fun updateAvailable(installedTags: List<String>, releases: List<Release>): Boolean {
        val installed = newestTag(installedTags) ?: return false
        val stable = releases.firstOrNull { !it.prerelease } ?: return false
        return AppVersion.isNewer(stable.tag, installed)
    }
}
