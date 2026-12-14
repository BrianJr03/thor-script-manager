package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptRepository
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.games.GamesRepository
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.SnapshotsSpec
import jr.brian.thorsm.data.progress.RunProgressRepository
import jr.brian.thorsm.data.root.RootCommands
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** A version folder's snapshots as last listed, with names for the games they hold. */
data class SnapshotsData(
    /** The folder has a list; false before the first one is made. */
    val listed: Boolean = false,
    /** In the list's order; [byEmulator] sorts them for the screens. */
    val snapshots: List<Snapshot> = emptyList(),
    /** Game names by emulator and key, from the games list; a key without one shows as itself. */
    val gameNames: Map<String, Map<String, String>> = emptyMap(),
    /** The whole app backups in the list, in its order (SaveScript with app backups). */
    val appBackups: List<AppBackup> = emptyList(),
)

/** A copy's dry run or run: SaveScript's answer for the request, or why there's none. */
data class CopyRead(val plan: CopyPlan?, val error: UiText?)

/** An export's or import's answer from SaveScript, or why there's none. */
data class TransferRead(val result: TransferResult?, val error: UiText?)

/** A refresh of the list: what could be read, and why the list couldn't be made again (null when it was). */
data class SnapshotsRead(val data: SnapshotsData, val error: UiText?)

/**
 * One profile's snapshots ([SnapshotsSpec]): makes the list (root), reads it with each snapshot's header, and puts a
 * snapshot back through the normal command path. One per profile that has the capability.
 */
class SnapshotsRepository(
    private val folders: VersionFolders,
    private val scripts: ScriptRepository,
    private val games: GamesRepository?,
    private val root: RootCommands,
    private val io: CoroutineDispatcher,
    /**
     * Follows restore, copy, export and import in the background with their progress, in versions that write it; null
     * (or an older version) runs them in the foreground through [ScriptRepository.run].
     */
    private val progress: RunProgressRepository? = null,
    /** Milliseconds since 1970; a test passes its own. */
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val profile = folders.profile
    val spec: SnapshotsSpec = requireNotNull(profile.snapshots) { "${profile.id} has no snapshots" }
    private val listCommand: ScriptCommandSpec = requireNotNull(profile.snapshotsListCommand(spec)) { "${profile.id} has no snapshots list" }
    private val restoreCommand: ScriptCommandSpec = requireNotNull(profile.restoreCommand(spec)) { "${profile.id} has no restore" }
    private val listFile: String = requireNotNull(listCommand.outputFile)
    private val movePlanCommand: ScriptCommandSpec? = profile.movePlanCommand(spec)
    private val moveCommand: ScriptCommandSpec? = profile.moveCommand(spec)
    private val exportCommand: ScriptCommandSpec? = profile.exportCommand(spec)
    private val importPlanCommand: ScriptCommandSpec? = profile.importPlanCommand(spec)
    private val importCommand: ScriptCommandSpec? = profile.importCommand(spec)

    /** The script can export and import snapshots (it may still be a version that doesn't know the commands). */
    val canTransfer: Boolean
        get() = exportCommand != null && importPlanCommand != null && importCommand != null &&
            spec.exportRequestFile != null && spec.importRequestFile != null

    /** [folder]'s last list, without making it again, each snapshot with its header's reason and games. */
    suspend fun read(folder: String): SnapshotsData {
        val list = folders.readFile(folder, listFile)?.let(SnapshotListParser::parse) ?: return SnapshotsData(gameNames = gameNames(folder))
        list.skipped.take(MAX_LOGGED_LINES).forEach { line -> AppLog.w(TAG) { "$listFile line ${line.number} skipped: ${line.reason}" } }
        if (list.skipped.size > MAX_LOGGED_LINES) AppLog.w(TAG) { "$listFile: ${list.skipped.size - MAX_LOGGED_LINES} more lines skipped" }
        val dest = SnapshotsFolder.of(folders.settingsText(folder), spec)
        if (dest == null && list.snapshots.isNotEmpty()) AppLog.w(TAG) { "${spec.destKey} in $folder isn't a folder ThorSM can read" }
        val snapshots = withContext(io) {
            list.snapshots.map { snapshot ->
                val meta = dest?.let { SnapshotMetaParser.readHeader(SnapshotsFolder.metaFile(it, snapshot)) }?.let(SnapshotMetaParser::parse)
                if (meta != null && !meta.belongsTo(snapshot)) {
                    AppLog.w(TAG) { "the header of ${snapshot.emulator}/${snapshot.id} names another snapshot; left out" }
                }
                withMeta(snapshot, meta)
            }
        }
        return SnapshotsData(listed = true, snapshots = snapshots, gameNames = gameNames(folder), appBackups = list.appBackups)
    }

    /**
     * Makes [folder]'s list again (the command has no launcher, so it needs root), then reads it. When that fails the
     * last list is still returned, with the reason. The run leaves no result banner: the snapshots screen shows its own.
     * Not [quiet], someone opened the screen or pressed Refresh, so a version ThorSM didn't install can ask whether to
     * trust it; a [quiet] run (after a restore) shows nothing and asks nothing ([ScriptRepository.runQuietly]).
     */
    suspend fun refresh(folder: String, quiet: Boolean = false): SnapshotsRead {
        val outcome = when {
            !root.isAvailable() -> null
            quiet -> scripts.runQuietly(folder, listCommand)
            else -> scripts.run(folder, listCommand, interactive = true)
        }
        if (outcome != null && scripts.state.value.lastOutcome == outcome) scripts.clearOutcome()
        val data = read(folder)
        val error = when {
            outcome == null -> UiText.Res(R.string.snapshots_needs_root)
            outcome is CommandOutcome.Failed -> outcome.message
            data.listed -> null
            else -> UiText.Res(R.string.snapshots_list_missing, listOf(listFile, profile.name))
        }
        if (error != null) AppLog.w(TAG) { "the snapshots list of $folder wasn't made: $outcome" }
        return SnapshotsRead(data, error)
    }

    /**
     * Puts [snapshot] back with `restore <emulator> <id>` ([runLong]): the file check first, its progress while it runs,
     * and its result on every screen (done, failed, or a warning when another snapshot or restore held SaveScript's
     * lock). It waits for SaveScript, which checks the snapshot, closes the emulator, keeps the current files in a
     * pre-restore snapshot and copies. Null when nothing ran (no root: there's no launcher for it).
     */
    suspend fun restore(folder: String, snapshot: Snapshot): CommandOutcome? {
        val command = restoreCommand.withValues(listOf(snapshot.emulator, snapshot.id))
        if (command == null) {
            AppLog.w(TAG) { "not a snapshot SaveScript can restore: ${snapshot.emulator} ${snapshot.id}" }
            return CommandOutcome.Failed(folder, restoreCommand, UiText.Res(R.string.snapshots_invalid))
        }
        AppLog.i(TAG) { "restoring ${snapshot.emulator} ${snapshot.id} with $folder" }
        return runLong(folder, command, snapshot.emulator)
    }

    /**
     * Runs a long [command] on [subject] and waits for it: in the background with its progress on the bottom screen in
     * a version that writes it ([RunProgressRepository.runCommand]), else in the foreground through [ScriptRepository.run]
     * with the busy state. Either way its result goes on every screen.
     */
    private suspend fun runLong(folder: String, command: ScriptCommandSpec, subject: String?): CommandOutcome? {
        val follower = progress ?: return scripts.run(folder, command)
        return follower.runCommand(folder, command, subject)
    }

    /**
     * SaveScript's dry run of [request] (`move request plan`): what the copy would write, or, with no target container,
     * only the target app's containers. Quiet: no result banner, no trust question.
     */
    suspend fun planMove(folder: String, request: CopyRequest): CopyRead = runMove(folder, request, movePlanCommand, plan = true)

    /**
     * Copies [request] (`move request`) like a restore ([runLong]): its progress, its result on every screen, and
     * SaveScript closes the target app and takes a pre-move snapshot first. Then reads what it wrote.
     */
    suspend fun move(folder: String, request: CopyRequest): CopyRead = runMove(folder, request, moveCommand, plan = false)

    private suspend fun runMove(folder: String, request: CopyRequest, command: ScriptCommandSpec?, plan: Boolean): CopyRead {
        val requestFile = spec.moveRequestFile
        val outputFile = movePlanCommand?.outputFile
        if (command == null || requestFile == null || outputFile == null) return CopyRead(null, UiText.Res(R.string.copy_save_unavailable))
        val text = request.requestText() ?: return CopyRead(null, UiText.Res(R.string.copy_save_invalid))
        if (!root.isAvailable()) return CopyRead(null, UiText.Res(R.string.copy_save_needs_root))
        folders.writeUserFile(folder, requestFile, text).onFailure { e ->
            AppLog.w(TAG, e) { "cannot write $requestFile in $folder" }
            return CopyRead(null, UiText.Res(R.string.settings_save_failed, listOf(requestFile, e.message.orEmpty())))
        }
        AppLog.i(TAG) { "${if (plan) "planning" else "running"} move ${request.sourceEmulator} ${request.snapshot} -> ${request.targetEmulator} ${request.targetContainer ?: "-"}" }
        val outcome = if (plan) scripts.runQuietly(folder, command) else runLong(folder, command, request.sourceEmulator)
        if (plan && outcome != null && scripts.state.value.lastOutcome == outcome) scripts.clearOutcome()
        // An older answer (another request, or a run that never wrote one) is no answer.
        val answer = folders.readFile(folder, outputFile)?.let(CopyPlanParser::parse)?.takeIf { it.isFor(request) && (it.state == CopyState.PLAN) == plan }
        if (answer != null) return CopyRead(answer, null)
        AppLog.w(TAG) { "no $outputFile for the move from $folder: $outcome" }
        return CopyRead(null, (outcome as? CommandOutcome.Failed)?.message ?: UiText.Res(R.string.copy_save_no_answer))
    }

    /**
     * Exports [request] (`export request`) to Download/SaveScript-export like a copy ([runLong]): its progress and its
     * result on every screen. Then reads what SaveScript wrote.
     */
    suspend fun export(folder: String, request: ExportRequest): TransferRead {
        val text = request.requestText() ?: return TransferRead(null, UiText.Res(R.string.snapshots_transfer_invalid))
        val read = runTransfer(folder, TransferKind.EXPORT, spec.exportRequestFile, text, exportCommand, plan = false, subject = request.emulator)
        val result = read.result ?: return read
        return if (result.isExportOf(request)) read else TransferRead(null, UiText.Res(R.string.snapshots_transfer_no_answer))
    }

    /** SaveScript's dry run of importing [request] (`import request plan`). Quiet: no result banner, no trust question. */
    suspend fun planImport(folder: String, request: ImportRequest): TransferRead = runImport(folder, request, importPlanCommand, plan = true)

    /** Imports [request] (`import request`, [runLong]): it adds a snapshot and never restores. */
    suspend fun importSnapshot(folder: String, request: ImportRequest): TransferRead = runImport(folder, request, importCommand, plan = false)

    /** The export at [path] (as SaveScript names it) as the app reaches it, to share it; null when it can't. */
    suspend fun exportedFile(path: String): File? = withContext(io) {
        if (!folders.hasAccess()) return@withContext null
        ExportFiles.appFile(path, folders.download, VersionFolders.SHELL_DOWNLOAD)?.takeIf { it.isFile }
    }

    /** The export files ThorSM can see in Download/SaveScript-export and Download, newest first. */
    suspend fun importFiles(): List<ImportFile> = withContext(io) {
        try {
            ExportFiles.list(folders.download, VersionFolders.SHELL_DOWNLOAD)
        } catch (e: SecurityException) {
            AppLog.w(TAG, e) { "cannot list the export files" }
            emptyList()
        }
    }

    private suspend fun runImport(folder: String, request: ImportRequest, command: ScriptCommandSpec?, plan: Boolean): TransferRead {
        val text = request.requestText() ?: return TransferRead(null, UiText.Res(R.string.snapshots_transfer_invalid))
        val read = runTransfer(folder, TransferKind.IMPORT, spec.importRequestFile, text, command, plan, subject = request.target)
        val result = read.result ?: return read
        // Another file's answer (a run that never wrote one) is no answer.
        return if (result.isImportOf(request)) read else TransferRead(null, UiText.Res(R.string.snapshots_transfer_no_answer))
    }

    /**
     * Writes [requestFile], runs [command] (quietly for a [plan], else [runLong] on [subject]) and reads
     * savescript_transfer.txt. An answer older than this run, of the other kind, or a plan for a run (or the other way
     * round), is no answer.
     */
    private suspend fun runTransfer(
        folder: String,
        kind: TransferKind,
        requestFile: String?,
        text: String,
        command: ScriptCommandSpec?,
        plan: Boolean,
        subject: String?,
    ): TransferRead {
        val outputFile = importPlanCommand?.outputFile
        if (command == null || requestFile == null || outputFile == null) return TransferRead(null, UiText.Res(R.string.snapshots_transfer_unavailable))
        if (!root.isAvailable()) return TransferRead(null, UiText.Res(R.string.snapshots_transfer_needs_root))
        folders.writeUserFile(folder, requestFile, text).onFailure { e ->
            AppLog.w(TAG, e) { "cannot write $requestFile in $folder" }
            return TransferRead(null, UiText.Res(R.string.settings_save_failed, listOf(requestFile, e.message.orEmpty())))
        }
        val since = clock() / MS_PER_S
        AppLog.i(TAG) { "${if (plan) "planning" else "running"} ${kind.word} with $folder" }
        val outcome = if (plan) scripts.runQuietly(folder, command) else runLong(folder, command, subject)
        if (plan && outcome != null && scripts.state.value.lastOutcome == outcome) scripts.clearOutcome()
        val answer = folders.readFile(folder, outputFile)?.let(TransferResultParser::parse)?.takeIf { it.answers(kind, plan, since) }
        if (answer != null) return TransferRead(answer, null)
        AppLog.w(TAG) { "no $outputFile for the ${kind.word} from $folder: $outcome" }
        return TransferRead(null, (outcome as? CommandOutcome.Failed)?.message ?: UiText.Res(R.string.snapshots_transfer_no_answer))
    }

    /** Names for the games in [folder]'s games list, by emulator and key. Empty without one. */
    private suspend fun gameNames(folder: String): Map<String, Map<String, String>> {
        val games = games ?: return emptyMap()
        val units = try {
            games.read(folder).list?.units
        } catch (e: IOException) {
            AppLog.w(TAG, e) { "cannot read the games of $folder" }
            null
        } ?: return emptyMap()
        return units.groupBy { it.emulator }.mapValues { (_, units) ->
            units.mapNotNull { unit -> unit.name?.let { unit.key to it } }.toMap()
        }
    }

    private companion object {
        const val TAG = "SnapshotsRepository"
        const val MAX_LOGGED_LINES = 10
        const val MS_PER_S = 1_000L
    }
}
