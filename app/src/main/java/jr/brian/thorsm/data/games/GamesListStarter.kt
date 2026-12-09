package jr.brian.thorsm.data.games

import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Has every script with a games choice (SaveScript) make its games list once per app run, whichever script is
 * selected, so the screens can say when games need choosing without anyone opening a picker first. It follows each
 * script's target version (the running one, else the one that ran last, else the newest) and asks again when that
 * changes, through [GamesRepository.makeListOnce], which the screens' own requests share.
 */
@Singleton
class GamesListStarter @Inject constructor(
    private val registry: ProfileRegistry,
    private val repositories: ScriptRepositories,
    @param:AppScope private val scope: CoroutineScope,
) {
    private val _folders = MutableStateFlow<Map<String, String>>(emptyMap())

    /** The version folder followed for each script with a games choice, by profile id. */
    val folders: StateFlow<Map<String, String>> = _folders.asStateFlow()

    private var started = false

    /** Starts following; once per app run (when the app opens), later calls do nothing. */
    fun start() {
        if (started) return
        started = true
        registry.profiles.forEach { profile ->
            val services = repositories.get(profile.id)
            val games = services.games ?: return@forEach
            scope.launch {
                targetFolders(services.scripts).collect { folder ->
                    _folders.update { it + (profile.id to folder) }
                    games.makeListOnce(folder)
                }
            }
        }
    }

    private fun targetFolders(scripts: ScriptRepository): Flow<String> = followedFolder(
        current = { scripts.state.value.targetFolder },
        // Not loaded yet, or no storage access yet (the first run): read the versions (again).
        needsRefresh = { scripts.state.value.let { !it.loaded || !it.storageGranted } },
        refresh = { scripts.refresh() },
    )
}

/** How often a followed script's target version is looked at. Reading it costs nothing; refreshing it is rare. */
const val FOLLOW_MS = 30_000L

/**
 * A script's target version folder each time it changes. It looks at [current] every [periodMs] rather than collecting
 * the script's state: collecting would make that script's repository poll the root shell every few seconds even
 * while it isn't on screen. [refresh] runs first whenever [needsRefresh] says the state isn't there yet.
 */
fun followedFolder(
    current: () -> String?,
    needsRefresh: () -> Boolean,
    refresh: suspend () -> Unit,
    periodMs: Long = FOLLOW_MS,
): Flow<String> = flow {
    while (true) {
        if (needsRefresh()) refresh()
        current()?.let { emit(it) }
        delay(periodMs)
    }
}.distinctUntilChanged()
