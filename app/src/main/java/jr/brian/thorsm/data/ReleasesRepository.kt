package jr.brian.thorsm.data

import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.alerts.SeenReleases
import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.install.VersionInstaller
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.script.ReleasePackage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ReleasesState(
    val releases: List<Release> = emptyList(),
    /** A list came in from GitHub (it may be empty); false until then. */
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val install: InstallProgress? = null,
)

data class InstallProgress(val tag: String, val pkg: ReleasePackage, val bytes: Long, val total: Long)

/** One profile's GitHub releases (fetched on demand) and the install in progress. */
class ReleasesRepository(
    private val profile: ScriptProfile,
    private val github: GitHubReleasesClient,
    private val installer: VersionInstaller,
    val seen: SeenReleases,
) {
    private val _state = MutableStateFlow(ReleasesState())
    val state: StateFlow<ReleasesState> = _state.asStateFlow()

    suspend fun load(force: Boolean = false) {
        if (_state.value.loading || (!force && _state.value.releases.isNotEmpty())) return
        _state.update { it.copy(loading = true, error = null) }
        github.releases(profile)
            .onSuccess { list ->
                _state.update { it.copy(releases = list, loaded = true, loading = false) }
                seen.markSeen(list)
            }
            .onFailure { e ->
                AppLog.w(TAG, e) { "releases failed" }
                _state.update { it.copy(loading = false, error = e.message ?: e.javaClass.simpleName) }
            }
    }

    /** A list fetched elsewhere (the background release check), so Browse shows it without fetching again. */
    suspend fun offer(list: List<Release>) {
        _state.update { if (it.loading) it else it.copy(releases = list, loaded = true, error = null) }
        seen.markSeen(list)
    }

    /** Installs [pkg] of [release] and returns the folder name. */
    suspend fun install(release: Release, pkg: ReleasePackage): Result<String> {
        _state.update { it.copy(install = InstallProgress(release.tag, pkg, 0, -1)) }
        return installer.install(release, pkg) { bytes, total ->
            _state.update { it.copy(install = InstallProgress(release.tag, pkg, bytes, total)) }
        }.also { _state.update { it.copy(install = null) } }
    }

    private companion object {
        const val TAG = "ReleasesRepository"
    }
}
