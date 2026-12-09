package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.ScriptProfile

/** Whether a version's files may run as root now. */
sealed interface GateResult {
    data object Open : GateResult

    /**
     * Not run, and [message] says why. [banner]: show it as the command's result (the user didn't just choose this).
     * [why] is for the log.
     */
    data class Closed(val message: UiText, val banner: Boolean, val why: String) : GateResult
}

/**
 * The check right before every root command that runs a version's files: they must be the files ThorSM installed, or
 * ones the user chose to trust. A file that changed, appeared or went missing since then closes the gate. A version
 * with no record asks the user first ([TrustAsker]) when [check] is [interactive]: Trust records its files as they
 * are now and opens the gate. Without the user there (a restart in the background), it stays closed.
 *
 * Any app with storage access can write to the version folders in Download, and the root shell runs what is there.
 * The time left between this check and the shell reading the files is milliseconds.
 */
class ScriptFileGate(
    private val profile: ScriptProfile,
    private val hashes: VersionHashes,
    private val asker: TrustAsker,
    /** The folder as the root shell sees it, shown in the question. */
    private val shellPath: suspend (String) -> String,
) {
    suspend fun check(folder: String, interactive: Boolean): GateResult =
        when (val found = hashes.check(folder)) {
            FolderCheck.Match -> GateResult.Open
            is FolderCheck.Changed -> GateResult.Closed(UiText.Res(R.string.error_files_changed), banner = true, why = describe(found))
            FolderCheck.Unrecorded -> if (interactive) {
                ask(folder)
            } else {
                GateResult.Closed(UiText.Res(R.string.error_files_untrusted_auto), banner = true, why = WHY_UNRECORDED)
            }
        }

    private suspend fun ask(folder: String): GateResult =
        when (asker.ask(TrustRequest(profile.id, profile.name, folder, shellPath(folder)))) {
            TrustAnswer.TRUST -> hashes.recordNow(folder).fold(
                onSuccess = { GateResult.Open },
                onFailure = { e ->
                    GateResult.Closed(
                        UiText.Res(R.string.error_files_trust_failed, listOf(e.message.orEmpty())),
                        banner = true,
                        why = "$WHY_RECORD_FAILED: ${e.message}",
                    )
                },
            )
            TrustAnswer.REINSTALL, TrustAnswer.CANCEL ->
                GateResult.Closed(UiText.Res(R.string.error_files_not_trusted), banner = false, why = WHY_NOT_TRUSTED)
        }

    private fun describe(changed: FolderCheck.Changed): String =
        "changed ${changed.changed.sorted()}, added ${changed.added.sorted()}, missing ${changed.missing.sorted()}"

    private companion object {
        const val WHY_UNRECORDED = "no record of its files and nobody to ask"
        const val WHY_NOT_TRUSTED = "the user didn't trust its files"
        const val WHY_RECORD_FAILED = "could not record its files"
    }
}
