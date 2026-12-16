package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.games.LINUX_CONTAINER
import jr.brian.thorsm.data.games.PcLocation
import jr.brian.thorsm.data.games.STEAM_DATA_CONTAINER
import jr.brian.thorsm.data.snapshots.CopyPlan
import jr.brian.thorsm.data.snapshots.CopyRefusal
import jr.brian.thorsm.data.snapshots.CopyRequest
import jr.brian.thorsm.data.snapshots.CopyWarning
import jr.brian.thorsm.data.snapshots.SnapshotGames
import jr.brian.thorsm.ui.tools.WatchedEmulator

/** The steps of Copy save to…, in order. */
enum class CopyStep { GAME, APP, CONTAINER, REVIEW }

/** A PC game in the snapshot that can be copied: its key, its name and where its save folder is in its container. */
data class CopyGame(val key: String, val name: String, val location: PcLocation)

/** A container of the target app: its id, what screens call it, and whether it already has this game's save folder. */
data class CopyContainer(val id: String, val label: UiText, val hasGame: Boolean)

/** The target app's containers, while they're read and once they are. */
sealed interface CopyContainers {
    data object Loading : CopyContainers

    data class Ready(val containers: List<CopyContainer>) : CopyContainers

    data class Failed(val reason: UiText) : CopyContainers
}

/** SaveScript's dry run for the chosen target: being made, made, or why it couldn't be. */
sealed interface CopyPlanState {
    data object Loading : CopyPlanState

    data class Ready(val plan: CopyPlan) : CopyPlanState

    data class Failed(val reason: UiText) : CopyPlanState
}

/**
 * An open Copy save to… flow for [snapshot] of [source]: the [game], target [app] and [container] picked so far, the
 * dry run's [plan], the target profile folder picked when the plan says the profiles differ, and whether the
 * confirmation is open. Its changes are pure, so the steps can be tested without a device.
 */
data class CopyFlow(
    val source: String,
    val snapshot: String,
    val games: List<CopyGame>,
    val game: String? = null,
    val app: String? = null,
    val containers: CopyContainers? = null,
    val container: String? = null,
    val plan: CopyPlanState? = null,
    val profile: String? = null,
    val confirm: Boolean = false,
) {
    val step: CopyStep
        get() = when {
            game == null -> CopyStep.GAME
            app == null -> CopyStep.APP
            container == null -> CopyStep.CONTAINER
            else -> CopyStep.REVIEW
        }

    /** The step's number, 1 to [STEPS]. */
    val stepNumber: Int get() = step.ordinal + 1

    val chosenGame: CopyGame? get() = games.firstOrNull { it.key == game }

    val readyPlan: CopyPlan? get() = (plan as? CopyPlanState.Ready)?.plan

    /** The profile mismatch the plan warns about, if it does. */
    val profileMismatch: CopyWarning.ProfileMismatch?
        get() = readyPlan?.warnings?.filterIsInstance<CopyWarning.ProfileMismatch>()?.firstOrNull()

    /** Start can open the confirmation: the plan is in, SaveScript would copy, and a mismatched profile is picked. */
    val canStart: Boolean get() = readyPlan?.canCopy == true && (profileMismatch == null || profile != null)

    fun pickingGame(key: String): CopyFlow = if (games.none { it.key == key }) this else copy(game = key)

    fun pickingApp(id: String): CopyFlow = copy(app = id, containers = CopyContainers.Loading, container = null, plan = null, profile = null)

    fun withContainers(app: String, containers: CopyContainers): CopyFlow = if (this.app == app) copy(containers = containers) else this

    /** What the script is asked for to list [app]'s containers: the game, with no target container yet. */
    fun containersRequest(app: String): CopyRequest? = game?.let { CopyRequest(source, snapshot, it, app, targetContainer = null) }

    fun pickingContainer(id: String): CopyFlow = copy(container = id, plan = CopyPlanState.Loading, profile = null, confirm = false)

    /** The dry run for [request] is in; ignored when the choice changed meanwhile. */
    fun withPlan(request: CopyRequest, plan: CopyPlanState): CopyFlow {
        if (request.key != game || request.targetEmulator != app || request.targetContainer != container) return this
        // One profile to go to: it's picked already.
        val only = ((plan as? CopyPlanState.Ready)?.plan?.warnings?.filterIsInstance<CopyWarning.ProfileMismatch>()?.firstOrNull())
            ?.targets?.singleOrNull()
        return copy(plan = plan, profile = only)
    }

    /** B: closes the confirmation, else goes back a step; null closes the flow (from its first step). */
    fun back(): CopyFlow? = when {
        confirm -> copy(confirm = false)
        container != null -> copy(container = null, plan = null, profile = null)
        app != null -> copy(app = null, containers = null)
        // A snapshot with one game started past the first step.
        game != null && games.size > 1 -> copy(game = null)
        else -> null
    }

    /** What the script is asked to copy; null until a game, an app and a container are picked. */
    fun request(): CopyRequest? {
        val key = game ?: return null
        val app = app ?: return null
        val container = container ?: return null
        val mismatch = profileMismatch
        val mapping = if (mismatch != null && profile != null) mismatch.source to profile else null
        return CopyRequest(source, snapshot, key, app, container, mapping)
    }

    companion object {
        const val STEPS = 4

        /**
         * A flow for [snapshot] of [emulator]: its PC games ([SnapshotGames.Chosen] keys with a container, DroidDeck's
         * Linux games and Steam data left out since SaveScript won't copy them: Steam data is per Steam account), the one
         * game already picked when there's only one. Null when it has none to copy.
         */
        fun start(emulator: SnapshotEmulator, snapshot: String): CopyFlow? {
            val chosen = emulator.snapshot(snapshot)?.games as? SnapshotGames.Chosen ?: return null
            val games = chosen.keys.mapNotNull { key ->
                PcLocation.of(key)?.takeIf { it.container !in UNCOPYABLE }?.let { CopyGame(key, emulator.gameNames[key] ?: folderOf(it), it) }
            }
            if (games.isEmpty()) return null
            return CopyFlow(emulator.id, snapshot, games, game = games.singleOrNull()?.key)
        }

        private val UNCOPYABLE = setOf(LINUX_CONTAINER, STEAM_DATA_CONTAINER)

        private fun folderOf(location: PcLocation): String = location.path.trimEnd('/').substringAfterLast('/')
    }
}

/** Why SaveScript won't copy, in the user's words where ThorSM knows the reason, else in SaveScript's. */
fun refusalNote(refusal: CopyRefusal): UiText = when (refusal.code) {
    CopyRefusal.NO_CONTAINER -> UiText.Res(R.string.copy_save_refuse_missing)
    CopyRefusal.STEAM_USERDATA -> UiText.Res(R.string.copy_save_refuse_userdata)
    CopyRefusal.LINUX_GAME -> UiText.Res(R.string.copy_save_refuse_linux)
    else -> UiText.Res(R.string.copy_save_refuse_other, listOf(refusal.message))
}

/** How a copy ended, for the note under the snapshots' header. */
sealed interface CopyResult {
    /** [files] copied into [container] of [app]; SaveScript took a safety snapshot of the target first. */
    data class Done(val files: Int, val app: String, val container: UiText) : CopyResult

    /** It failed because of [reason]; [safetyTaken] when the target may have changed and the safety snapshot undoes it. */
    data class Failed(val reason: UiText, val safetyTaken: Boolean) : CopyResult
}

/** The PC apps [names] has installed: the targets a save can go to, the [source] app first. */
fun copyTargets(names: Map<String, WatchedEmulator>, pcEmulators: Set<String>, source: String): List<WatchedEmulator> =
    names.values.filter { it.id in pcEmulators && it.installed }
        .sortedWith(compareBy<WatchedEmulator> { it.id != source }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })

/** How a copy run by the script went, before the screens name the target. */
sealed interface CopyRun {
    data class Copied(val files: Int) : CopyRun

    data class Failed(val reason: UiText, val safetyTaken: Boolean) : CopyRun
}

/** Windows and launcher processes that never are the game: their names, lowercase. */
private val SYSTEM_EXES = setOf("start.exe", "winhandler.exe", "explorer.exe")
private const val WINDOWS_DIR = "c:/windows/"
private const val STEAM_LOADER = "steamclient_loader"
private const val EXE = ".exe"
private const val NAMES_SEPARATOR = ","

/**
 * The game among the processes SaveScript lists for a running app ([CopyWarning.AppRunning]'s names, ", " between):
 * the first `.exe` that isn't Windows' own or a launcher's (`C:/windows/...`, `start.exe`, `steamclient_loader...`).
 * Null when there's none.
 */
fun runningGame(names: String): String? = names.split(NAMES_SEPARATOR).map { it.trim() }.firstOrNull { name ->
    val path = name.replace('\\', '/').lowercase()
    val file = path.substringAfterLast('/')
    file.endsWith(EXE) && !path.startsWith(WINDOWS_DIR) && !file.startsWith(STEAM_LOADER) && file !in SYSTEM_EXES
}?.replace('\\', '/')?.substringAfterLast('/')

/** "GameNative is running (Balatro.exe). It's closed before the copy.", without the game when none is known. */
fun runningNote(appName: String, names: String): UiText = when (val game = runningGame(names)) {
    null -> UiText.Res(R.string.copy_save_warn_running, listOf(appName))
    else -> UiText.Res(R.string.copy_save_warn_running_game, listOf(appName, game))
}
