package jr.brian.thorsm.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.alerts.SeenReleases
import jr.brian.thorsm.data.apps.AppBackupsRepository
import jr.brian.thorsm.data.games.GamesRepository
import jr.brian.thorsm.data.games.SeenGames
import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.history.CommandTimingStore
import jr.brian.thorsm.data.history.RunHistoryStore
import jr.brian.thorsm.data.install.FolderLock
import jr.brian.thorsm.data.install.GitHubReleaseUnpacker
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.install.VersionInstaller
import jr.brian.thorsm.data.integrity.ScriptFileGate
import jr.brian.thorsm.data.integrity.SelfUpdateCheck
import jr.brian.thorsm.data.integrity.TrustPrompts
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.integrity.VersionLabels
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.capabilities
import jr.brian.thorsm.data.progress.RunProgressRepository
import jr.brian.thorsm.data.root.RootShell
import jr.brian.thorsm.data.script.ProcessStatsReader
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.data.snapshots.SnapshotsRepository
import jr.brian.thorsm.di.AppScope
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Everything that belongs to one script profile: its folders, history, releases and the repository screens use. */
class ProfileServices(
    val profile: ScriptProfile,
    val folders: VersionFolders,
    val history: RunHistoryStore,
    val releases: ReleasesRepository,
    val scripts: ScriptRepository,
    /** The games choice; null when the profile has none. */
    val games: GamesRepository?,
    /** The snapshot browser and restore; null when the profile has none. */
    val snapshots: SnapshotsRepository?,
    /** What each version folder's files were when ThorSM installed them, or when the user trusted them. */
    val hashes: VersionHashes,
    /** The script's live CPU and memory for Performance; null when the profile can't tell its process. */
    val processStats: ProcessStatsReader?,
    /** Whole app backups; null when the profile has none. */
    val appBackups: AppBackupsRepository? = null,
    /** The long runs followed through the progress file; null when the profile writes none. */
    val progress: RunProgressRepository? = null,
)

/**
 * One [T] per profile id, made by [create] on first use and kept for the app's life. Ids the registry doesn't know are
 * refused.
 */
class PerProfile<T : Any>(
    private val registry: ProfileRegistry,
    private val activeProfile: ActiveProfileStore,
    private val create: (ScriptProfile) -> T,
) {
    private val made = mutableMapOf<String, T>()

    /** [profileId]'s instance. Throws for an id the registry doesn't know. */
    fun get(profileId: String): T = synchronized(made) {
        made.getOrPut(profileId) {
            create(requireNotNull(registry.get(profileId)) { "unknown script profile $profileId" })
        }
    }

    /** The selected profile's instance. */
    val active: T get() = get(activeProfile.activeId)
}

/**
 * One [ProfileServices] per profile, so both screens (and the background release check) share one [ScriptRepository]
 * per script.
 */
@Singleton
class ScriptRepositories @Inject constructor(
    @ApplicationContext context: Context,
    registry: ProfileRegistry,
    activeProfile: ActiveProfileStore,
    store: DataStore<Preferences>,
    root: RootShell,
    github: GitHubReleasesClient,
    trust: TrustPrompts,
    settings: SettingsStore,
    @IoDispatcher io: CoroutineDispatcher,
    @AppScope scope: CoroutineScope,
) {
    private val services = PerProfile(registry, activeProfile) { profile ->
        val records = File(context.filesDir, "$HASHES_DIR/${profile.id}")
        val folders = VersionFolders(io, profile, VersionLabels(records)::read)
        val history = RunHistoryStore(store, profile)
        val hashes = VersionHashes(folders, records, io) { file, e ->
            AppLog.w(TAG, e) { "cannot read the record $file; its version counts as not installed by ThorSM" }
        }
        val folderLock = profile.lock?.let { FolderLock(it, root, folders, io) }
        val installer = VersionInstaller(context, github, folders, hashes, io, folderLock)
        val releases = ReleasesRepository(profile, github, installer, SeenReleases(store, profile.id))
        val selfUpdate = profile.selfUpdate?.let {
            val unpacker = GitHubReleaseUnpacker(github, profile, context.cacheDir)
            SelfUpdateCheck(folders, hashes, unpacker, File(context.cacheDir, "$SELF_UPDATE_DIR/${profile.id}"), io, folderLock)
        }
        val gate = ScriptFileGate(profile, hashes, trust, selfUpdate) { folder -> withContext(io) { folders.shellPath(folder) } }
        val scripts = ScriptRepository(root, folders, history, gate, scope, CommandTimingStore(store, profile.id), folderLock) {
            settings.startWithoutMenu(profile.id)
        }
        val games = if (profile.capabilities.games) GamesRepository(folders, scripts, SeenGames(store, profile.id), root, io) else null
        val progress = profile.progress?.let { RunProgressRepository(folders, scripts, root, scope) }
        val snapshots = if (profile.capabilities.snapshots) SnapshotsRepository(folders, scripts, games, root, io, progress) else null
        val processStats = if (profile.capabilities.processStats) ProcessStatsReader(root, profile.runtime) else null
        val appBackups = snapshots?.takeIf { profile.capabilities.appBackups }?.let { list ->
            progress?.let { AppBackupsRepository(folders, scripts, list, it, root, io) }
        }
        ProfileServices(profile, folders, history, releases, scripts, games, snapshots, hashes, processStats, appBackups, progress)
    }

    /** [profileId]'s services. Throws for an id the registry doesn't know. */
    fun get(profileId: String): ProfileServices = services.get(profileId)

    /** The selected profile's services. */
    val active: ProfileServices get() = services.active

    fun repository(profileId: String): ScriptRepository = get(profileId).scripts

    private companion object {
        const val TAG = "ScriptRepositories"

        /** The records of each profile's version folders, in the app's private files: `<files>/script_hashes/<id>/`. */
        const val HASHES_DIR = "script_hashes"

        /** Where a release is unpacked to check an update a script made from its own menu, in the app's cache. */
        const val SELF_UPDATE_DIR = "self_update_staging"
    }
}
