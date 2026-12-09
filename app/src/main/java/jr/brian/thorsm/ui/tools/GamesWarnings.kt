package jr.brian.thorsm.ui.tools

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.games.GamesListStarter
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** The scripts whose games need the user, selected or not. */
interface GamesWarningSource {
    /** The ids of the scripts the Watched emulators card would warn about: games to choose, or new games left out. */
    val profiles: StateFlow<Set<String>>
}

/**
 * The [GamesWarningSource], from the same summary as the card and the bottom screen's note ([readGamesNote]). Read
 * again when [GamesListStarter] moves to another version or the games change; never by watching a script's state,
 * which would poll its root shell.
 */
@Singleton
class GamesWarnings @Inject constructor(
    registry: ProfileRegistry,
    repositories: ScriptRepositories,
    starter: GamesListStarter,
    labels: AppLabels,
    @AppScope scope: CoroutineScope,
) : GamesWarningSource {
    @OptIn(ExperimentalCoroutinesApi::class)
    override val profiles: StateFlow<Set<String>> = registry.profiles.mapNotNull { profile ->
        val services = repositories.get(profile.id)
        val games = services.games ?: return@mapNotNull null
        val folder = starter.folders.map { it[profile.id] }.distinctUntilChanged()
        combine(folder, games.changes) { f, _ -> f }
            .mapLatest { f -> profile.id.takeIf { f != null && readGamesNote(services, labels, f) != null } }
    }.let { warnings ->
        combine(warnings) { ids -> ids.filterNotNull().toSet() }
    }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class GamesWarningsModule {
    @Binds
    abstract fun bindGamesWarnings(warnings: GamesWarnings): GamesWarningSource
}
