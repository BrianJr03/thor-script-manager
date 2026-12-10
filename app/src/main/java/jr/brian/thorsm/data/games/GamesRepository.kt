package jr.brian.thorsm.data.games

import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.GamesSpec
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.root.RootCommands
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File

/** A version folder's games: the list SaveScript wrote, each emulator's choice, and the games ThorSM has shown. */
data class GamesSnapshot(
    /** The games list with names filled in; null when the folder has none (yet). */
    val list: GamesList?,
    /**
     * Each emulator's chosen keys, for the watch list's emulators and then any others in the list. Null: no games line,
     * so nothing of that emulator is backed up.
     */
    val chosen: Map<String, List<String>?>,
    val seen: Map<String, Set<String>>,
    /** The emulators that run PC games, grouped by container ([GamesSpec.pcEmulators]). */
    val pcEmulators: Set<String> = emptySet(),
)

/** A refresh of the games list: what could be read, and why the list couldn't be made again (null when it was). */
data class GamesRead(val snapshot: GamesSnapshot, val error: UiText?)

/**
 * One profile's games choice ([GamesSpec]): runs the list command, reads its file and fills in the names SaveScript
 * left out, and reads and saves each emulator's games line. One per profile that has the capability.
 */
class GamesRepository(
    private val folders: VersionFolders,
    private val scripts: ScriptRepository,
    private val seen: SeenGames,
    private val root: RootCommands,
    private val io: CoroutineDispatcher,
) {
    // Root is asked directly: the snapshot's root flag is only filled while the script is on screen.
    private val listOnce = OncePerFolder(ready = { root.isAvailable() })
    private val profile = folders.profile
    val spec: GamesSpec = requireNotNull(profile.games) { "${profile.id} has no games choice" }
    private val command: ScriptCommandSpec = requireNotNull(profile.gamesCommand(spec)) { "${profile.id} has no games command" }
    private val listFile: String = requireNotNull(command.outputFile)
    private val names = GameNames(::readSmall)
    private val _changes = MutableStateFlow(0L)

    /**
     * Goes up each time the list is made again, a choice is saved or games are marked shown, from either screen, so
     * whatever shows a summary (the bottom screen's note) knows to read again.
     */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    /**
     * [folder]'s last games list, without making it again, with its choices and the games already shown. Without
     * [named], names SaveScript left out stay out (no PARAM.SFO reads), for a summary that only counts.
     */
    suspend fun read(folder: String, named: Boolean = true): GamesSnapshot {
        val list = readList(folder, named)
        val emulators = (folders.watchList(folder)?.items?.map { it.id }.orEmpty() + list?.emulators.orEmpty()).distinct()
        return GamesSnapshot(list, chosen(folder, emulators), seen.seen(emulators), spec.pcEmulators)
    }

    /** [snapshot] with its choices and seen games read again, after a save; the list itself is kept. */
    suspend fun reread(folder: String, snapshot: GamesSnapshot): GamesSnapshot {
        val emulators = snapshot.chosen.keys
        return snapshot.copy(chosen = chosen(folder, emulators), seen = seen.seen(emulators))
    }

    /**
     * Makes [folder]'s games list again (the command has no launcher, so it needs root), then reads it. When that fails,
     * the last list is still returned, with the reason. The run leaves no result banner on the other screens: the
     * games screens show it themselves. Not [quiet], someone opened a picker or pressed Try again, so a version ThorSM
     * didn't install can ask whether to trust it ([ScriptRepository.run]). A [quiet] run ([ScriptRepository.runQuietly])
     * shows nothing at all, not even the busy state or that question: a failure, or files it may not run, is only
     * logged.
     */
    suspend fun refresh(folder: String, quiet: Boolean = false): GamesRead {
        val outcome = when {
            !root.isAvailable() -> null
            quiet -> scripts.runQuietly(folder, command)
            else -> scripts.run(folder, command, interactive = true)
        }
        if (outcome != null && scripts.state.value.lastOutcome == outcome) scripts.clearOutcome()
        val snapshot = read(folder)
        val error = when {
            outcome == null -> UiText.Res(R.string.games_needs_root)
            outcome is CommandOutcome.Failed -> outcome.message
            snapshot.list != null -> null
            folders.firstExisting(folder, listOf(listFile)) != null -> UiText.Res(R.string.games_list_unreadable, listOf(listFile))
            else -> UiText.Res(R.string.games_list_missing, listOf(listFile, profile.name))
        }
        if (quiet && error != null) AppLog.w(TAG) { "the games list of $folder wasn't made in the background: $outcome" }
        _changes.update { it + 1 }
        return GamesRead(snapshot, error)
    }

    /**
     * Makes [folder]'s games list once for this run of the app (root only), whichever screen or script asks first,
     * quietly in the background; later calls for the folder do nothing. Picker open and Try again call [refresh]
     * instead, on purpose, and show it. Null when nothing ran now; the result also reaches every reader through
     * [changes]. Nobody asked for it, so it never asks whether to trust a version.
     */
    suspend fun makeListOnce(folder: String): GamesRead? = listOnce.run(folder) { refresh(folder, quiet = true) }

    /**
     * Saves [ticked] as [emulator]'s games line in [folder] ([VersionFolders.writeGames]); [listed] is every key the list
     * has for it, and all of them count as shown once saved.
     */
    suspend fun save(folder: String, emulator: String, ticked: List<String>, listed: Set<String>): Result<Unit> =
        folders.writeGames(folder, emulator, ticked, listed).onSuccess {
            seen.markSeen(emulator, listed)
            _changes.update { it + 1 }
        }

    /** Marks [keys] of [emulator] as shown, so they're no longer new. */
    suspend fun markSeen(emulator: String, keys: Collection<String>) {
        seen.markSeen(emulator, keys)
        _changes.update { it + 1 }
    }

    private suspend fun chosen(folder: String, emulators: Collection<String>): Map<String, List<String>?> {
        val conf = folders.settingsText(folder).orEmpty()
        return emulators.associateWith { GamesConf.chosen(conf, spec, it) }
    }

    private suspend fun readList(folder: String, named: Boolean): GamesList? {
        val text = folders.readFile(folder, listFile) ?: return null
        val list = GamesListParser.parse(text)
        if (list == null) {
            AppLog.w(TAG) { "$listFile in $folder has no GAMES header" }
            return null
        }
        list.skipped.take(MAX_LOGGED_LINES).forEach { line ->
            AppLog.w(TAG) { "$listFile line ${line.number} skipped: ${line.reason}" }
        }
        if (list.skipped.size > MAX_LOGGED_LINES) {
            AppLog.w(TAG) { "$listFile: ${list.skipped.size - MAX_LOGGED_LINES} more lines skipped" }
        }
        return if (named) withContext(io) { names.named(list) } else list
    }

    /** A small file on the device ([GameNames.appPath]), or null when it's missing, unreadable or too big for a name. */
    private fun readSmall(path: String): ByteArray? {
        val file = File(GameNames.appPath(path))
        if (!file.isFile || file.length() > GameNames.MAX_SFO_BYTES) return null
        return runCatching { file.readBytes() }.onFailure { AppLog.w(TAG, it) { "cannot read $file" } }.getOrNull()
    }

    private companion object {
        const val TAG = "GamesRepository"
        const val MAX_LOGGED_LINES = 10
    }
}
