package jr.brian.thorsm.domain

import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.ScriptProfile

/** Whether a script runs, and when it doesn't, whether it was stopped or its process went away. */
enum class RunState {
    RUNNING,
    STOPPED,

    /** The script's own status file still says it runs, but no process does: it was killed, not stopped. */
    STOPPED_UNEXPECTEDLY;

    companion object {
        /**
         * From whether the process runs ([processRunning], null when root can't tell) and whether the script's status
         * file says its last command was a start that came up. Null while it can't be known.
         */
        fun of(processRunning: Boolean?, statusSaysRunning: Boolean): RunState? = when (processRunning) {
            null -> null
            true -> RUNNING
            false -> if (statusSaysRunning) STOPPED_UNEXPECTEDLY else STOPPED
        }
    }
}

/** Which start to run again for a script that stopped unexpectedly. */
object StartAgain {
    /**
     * The command for [folder]: the app's last start of that folder (so the same mode); else, when the app never started
     * it (Handheld Settings, a boot start), the profile's start in [statusMode] (the mode its status file reports); else
     * the profile's first start. Null for a profile without a start.
     */
    fun command(profile: ScriptProfile, folder: String, history: List<RunRecord>, statusMode: String?): ScriptCommandSpec? {
        val starts = profile.commands.filter { it.isStart }
        val fromHistory = history.lastOrNull { it.folderName == folder && it.command.isStart }?.command
        return fromHistory?.let { last -> starts.firstOrNull { it.id == last.id } }
            ?: starts.firstOrNull { statusMode != null && it.mode == statusMode }
            ?: starts.firstOrNull()
    }
}
