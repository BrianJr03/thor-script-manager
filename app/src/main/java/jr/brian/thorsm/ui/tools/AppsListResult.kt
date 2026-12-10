package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.profile.ScriptCommandSpec

/** Where a run of the script's apps list stands, as the apps picker sees it. */
sealed interface AppsListResult {
    /** Still running: through root, from Run script as Root while the app waits, or in AynRamScript's window. */
    data object Waiting : AppsListResult

    /** The script wrote the list: read it. */
    data object Done : AppsListResult

    /** No list: [message] says why, and the picker offers Try again. */
    data class Failed(val message: UiText) : AppsListResult
}

/** What [outcome], the apps list run's result, means for the picker. */
fun appsListResult(outcome: CommandOutcome): AppsListResult = when (outcome) {
    is CommandOutcome.Done -> AppsListResult.Done
    is CommandOutcome.Warning -> AppsListResult.Failed(UiText.Res(R.string.apps_list_failed, listOf(outcome.warning.advice)))
    is CommandOutcome.Failed -> AppsListResult.Failed(UiText.Res(R.string.apps_list_failed, listOf(outcome.message)))
}

/**
 * Where the apps list [command] for [folder] stands in [snapshot], after it started without a result (no root, so the
 * user runs it from Run script as Root, or it opened AynRamScript's window). With nothing waiting and no result for it,
 * the user stopped waiting (Cancel in the no-root dialog): the list was never made.
 */
fun appsListResult(snapshot: ScriptSnapshot, folder: String, command: ScriptCommandSpec): AppsListResult {
    val manual = snapshot.manualRun?.let { it.folder == folder && it.command == command } == true
    val window = snapshot.windowRun?.let { it.folder == folder && it.command == command } == true
    if (manual || window) return AppsListResult.Waiting
    val outcome = snapshot.lastOutcome?.takeIf { it.folder == folder && it.command == command }
    return outcome?.let(::appsListResult) ?: AppsListResult.Failed(UiText.Res(R.string.apps_list_canceled))
}
