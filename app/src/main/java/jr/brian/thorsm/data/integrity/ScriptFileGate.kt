package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.profile.ScriptProfile

/** Whether a version's files may run as root now. */
sealed interface GateResult {
    data object Open : GateResult

    /**
     * Open: the files changed because the script updated itself from its own menu, and they match the official release
     * ([SelfUpdateCheck]). [notice] tells the user, once.
     */
    data class Updated(val notice: UiText) : GateResult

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
 *
 * Files that changed are checked by [selfUpdate] when the profile has one: an update the script made from its own
 * menu that matches the official release opens the gate ([GateResult.Updated]); anything else keeps it closed.
 */
class ScriptFileGate(
    private val profile: ScriptProfile,
    private val hashes: VersionHashes,
    private val asker: TrustAsker,
    /** Checks changed files for an update the script made from its own menu; null when the script can't make one. */
    private val selfUpdate: SelfUpdateCheck? = null,
    /** The folder as the root shell sees it, shown in the question. */
    private val shellPath: suspend (String) -> String,
) {
    suspend fun check(folder: String, interactive: Boolean): GateResult =
        when (val found = hashes.check(folder)) {
            FolderCheck.Match -> GateResult.Open
            is FolderCheck.Changed -> changed(folder, found)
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

    private suspend fun changed(folder: String, found: FolderCheck.Changed): GateResult {
        val blocked = GateResult.Closed(UiText.Res(R.string.error_files_changed), banner = true, why = describe(found))
        val check = selfUpdate ?: return blocked
        return when (val result = check.check(folder)) {
            is SelfUpdateResult.Accepted ->
                GateResult.Updated(UiText.Res(R.string.notice_self_updated, listOf(profile.name, result.from, result.to)))
            is SelfUpdateResult.Rejected -> blocked.copy(why = "${blocked.why}; $WHY_NOT_AN_UPDATE: ${result.why}")
            is SelfUpdateResult.Unreachable -> GateResult.Closed(
                UiText.Res(R.string.error_files_changed_offline),
                banner = true,
                why = "${blocked.why}; $WHY_UNREACHABLE: ${result.why}",
            )
            is SelfUpdateResult.Locked -> GateResult.Closed(
                UiText.Res(R.string.error_folder_locked, listOf(profile.name)),
                banner = true,
                why = "${blocked.why}; $WHY_LOCKED: ${result.why}",
            )
        }
    }

    private fun describe(changed: FolderCheck.Changed): String =
        "changed ${changed.changed.sorted()}, added ${changed.added.sorted()}, missing ${changed.missing.sorted()}"

    private companion object {
        const val WHY_UNRECORDED = "no record of its files and nobody to ask"
        const val WHY_NOT_TRUSTED = "the user didn't trust its files"
        const val WHY_RECORD_FAILED = "could not record its files"
        const val WHY_NOT_AN_UPDATE = "not an official update"
        const val WHY_UNREACHABLE = "could not check it against the release"
        const val WHY_LOCKED = "an official update, but its folder stays locked"
    }
}
