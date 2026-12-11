package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.snapshots.ImportFile
import jr.brian.thorsm.data.snapshots.ImportProfile
import jr.brian.thorsm.data.snapshots.ImportRequest
import jr.brian.thorsm.data.snapshots.ImportTarget
import jr.brian.thorsm.data.snapshots.ImportTargetState
import jr.brian.thorsm.data.snapshots.TransferError
import jr.brian.thorsm.data.snapshots.TransferErrorCode
import jr.brian.thorsm.data.snapshots.TransferResult
import java.io.File

/** The steps of Import, in order. */
enum class ImportStep { FILE, REVIEW }

/** The export files found in Download, while they're looked for and once they are. */
sealed interface ImportFiles {
    data object Loading : ImportFiles

    data class Ready(val files: List<ImportFile>) : ImportFiles
}

/** SaveScript's dry run of the import: being made, made, or why it couldn't be. */
sealed interface ImportPlanState {
    data object Loading : ImportPlanState

    data class Ready(val result: TransferResult) : ImportPlanState

    data class Failed(val reason: UiText) : ImportPlanState
}

/**
 * An open Import flow: the export [files] found, the [file] picked (from the list or the system picker), SaveScript's
 * dry run and the apps it can go to ([candidates], kept while the run is made again), the [target] app and Eden
 * [profile] picked, and the request the dry run answers ([plannedFor]). [pickError] says why a file from the system
 * picker can't be used (its copy failed, or it isn't an export). Its changes are pure, so the steps can be tested without a device.
 */
data class ImportFlow(
    val files: ImportFiles = ImportFiles.Loading,
    val file: ImportFile? = null,
    val plan: ImportPlanState? = null,
    val candidates: List<ImportTarget> = emptyList(),
    /** The app the snapshot came from (`SRC`): any other target is named in the request (`AS`). */
    val source: String? = null,
    val target: String? = null,
    val profile: String? = null,
    val plannedFor: ImportRequest? = null,
    val pickError: UiText? = null,
    /** A file from the system picker that SaveScript can't read is being copied into Download/SaveScript-export. */
    val copying: Boolean = false,
) {
    val step: ImportStep get() = if (file == null) ImportStep.FILE else ImportStep.REVIEW

    /** The step's number, 1 to [STEPS]. */
    val stepNumber: Int get() = step.ordinal + 1

    val result: TransferResult? get() = (plan as? ImportPlanState.Ready)?.result

    /** The target's Eden profiles, when it has some. */
    val profiles: List<ImportProfile> get() = result?.profiles.orEmpty()

    /** There's a choice of app and none is picked yet. */
    val needsTarget: Boolean get() = target == null && candidates.size > 1

    /** The target has several profiles and none is picked yet. */
    val needsProfile: Boolean get() = profile == null && profiles.size > 1

    /**
     * Why SaveScript won't import, unless it only asks for a choice the review offers (an app to go to, or a profile).
     * Null when nothing stands in the way.
     */
    val blockingError: TransferError?
        get() {
            val error = result?.error ?: return null
            // A plan SaveScript would refuse still lists what it found; these two only ask for a pick the review offers.
            return when (error.known) {
                TransferErrorCode.NEEDS_AS -> error.takeIf { candidates.isEmpty() }
                TransferErrorCode.NEEDS_PROFILE -> error.takeIf { profiles.size < 2 }
                else -> error
            }
        }

    /** The dry run in is for another app than the one picked: it has to be made again first. */
    val needsReplan: Boolean get() = result != null && plannedFor != planRequest()

    /** Import can run: the plan is in and is for this choice, nothing blocks it, and the app and profile are picked. */
    val canImport: Boolean get() = result != null && !needsReplan && blockingError == null && target != null && !needsProfile

    /** Picks [file] and starts its dry run. */
    fun pickingFile(file: ImportFile): ImportFlow = ImportFlow(files = files, file = file, plan = ImportPlanState.Loading)

    /** The system picker gave a file that can't be used, because of [reason]. */
    fun withPickError(reason: UiText): ImportFlow = copy(pickError = reason, copying = false)

    /** A picked file is being copied to where SaveScript can read it. */
    fun copyingDocument(): ImportFlow = copy(copying = true, pickError = null)

    fun withFiles(files: List<ImportFile>): ImportFlow = copy(files = ImportFiles.Ready(files))

    /** Picks the app it goes to; the dry run is made again for a related app (its profiles may differ). */
    fun pickingTarget(id: String): ImportFlow {
        if (candidates.none { it.emulator == id } || id == target) return this
        val next = copy(target = id, profile = null)
        return if (next.planRequest() == plannedFor) next else next.copy(plan = ImportPlanState.Loading)
    }

    fun pickingProfile(id: String): ImportFlow = if (profiles.none { it.id == id }) this else copy(profile = id)

    /**
     * The dry run for [request] is in; ignored when the choice changed meanwhile. The apps it can go to add to the
     * ones already known (a plan for one app may list only that one). The app is picked when there's one to go to, or
     * else the same app; the profile when there's one.
     */
    fun withPlan(request: ImportRequest, plan: ImportPlanState): ImportFlow {
        if (request != planRequest()) return this
        val result = (plan as? ImportPlanState.Ready)?.result
        val found = result?.candidates.orEmpty()
        val candidates = candidates + found.filter { new -> candidates.none { it.emulator == new.emulator } }
        val source = result?.source?.emulator ?: source
        val target = target?.takeIf { id -> candidates.any { it.emulator == id } }
            ?: candidates.singleOrNull()?.emulator
            ?: candidates.firstOrNull { it.emulator == source }?.emulator
            ?: candidates.firstOrNull { it.state == ImportTargetState.OK }?.emulator
        val profile = result?.profiles?.singleOrNull()?.id
        return copy(plan = plan, candidates = candidates, source = source, target = target, profile = profile, plannedFor = request)
    }

    /** What the dry run is asked: the file, and the app when it isn't the one the snapshot came from (`AS`). */
    fun planRequest(): ImportRequest? {
        val file = file ?: return null
        return ImportRequest(file.path, target = target?.takeIf { it != source })
    }

    /** What the import is asked: [planRequest] with the profile. */
    fun request(): ImportRequest? = planRequest()?.copy(profile = profile)

    /** B: the review goes back to the files; from the files, null closes the flow. */
    fun back(): ImportFlow? = if (file != null) ImportFlow(files = files) else null

    companion object {
        const val STEPS = 2
    }
}

/** How an export ended. */
sealed interface ExportResult {
    /** Written to [path] (as SaveScript names it), [bytes] long; [file] is how the app reaches it, null when it can't. */
    data class Done(val path: String, val bytes: Long, val file: File?) : ExportResult {
        val name: String get() = path.substringAfterLast('/')
    }

    data class Failed(val reason: UiText) : ExportResult
}

/** How an import ended, for the note under the header. */
sealed interface ImportResult {
    /** Added as [snapshot] of [emulator]. */
    data class Done(val emulator: String, val snapshot: String) : ImportResult

    data class Failed(val reason: UiText) : ImportResult
}

/** How an import run by the script went. */
sealed interface ImportRun {
    data class Done(val emulator: String, val snapshot: String) : ImportRun

    data class Failed(val reason: UiText) : ImportRun
}

/** What the bottom screen shows during Import: the focused file, or the review's note. */
sealed interface ImportPanel {
    data class FileFocused(val file: ImportFile?) : ImportPanel

    data object Reviewing : ImportPanel
}

/** Why SaveScript didn't export or import, in the user's words where ThorSM knows the code, else in SaveScript's. */
fun transferReason(error: TransferError): UiText = error.known?.let { UiText.Res(it.messageRes) }
    ?: UiText.Res(R.string.snapshots_transfer_error_other, listOf(error.message.ifEmpty { error.code }))

/** SaveScript's code when restore refuses an imported PC snapshot whose container isn't on this device. */
private val NEEDS_MOVE = Regex("""(^|\s)needs-move:""")

/**
 * [outcome] is a restore SaveScript refused because the save needs Copy save instead: its status line is
 * `restore failed: needs-move: the container of <key> is gone (<container>), nothing changed`.
 */
fun restoreNeedsMove(outcome: CommandOutcome?): Boolean =
    outcome?.command?.id == SaveScriptCommands.RESTORE.id && outcome.scriptText?.let(NEEDS_MOVE::containsMatchIn) == true

/** A snapshot id starts with its date: `<emu>_2026-12-09_222144...`. */
private val EXPORT_NAME = Regex("""^([A-Za-z0-9._-]+?)_\d{4}-\d{2}-\d{2}_""")

/** The emulator id an export file's name starts with (`<emu>_<snapshot id>.savescript.tar`); null without one. */
fun exportFileEmulator(name: String): String? = EXPORT_NAME.find(name)?.groupValues?.get(1)
