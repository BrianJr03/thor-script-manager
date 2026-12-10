package jr.brian.thorsm.domain

import jr.brian.thorsm.data.conf.ConfEditor
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.data.profile.WindowSkip

/**
 * "Start without the menu" in Settings: a start that skips the script's own window ([WindowSkip]). Only versions that
 * take the argument get it, so turning it on never breaks an older version's start.
 */
object SkipMenu {
    /** [entryText], a version's control script, takes [skip]'s argument: it names it as a whole word. */
    fun supported(skip: WindowSkip, entryText: String?): Boolean =
        entryText != null && Regex("""\b${Regex.escape(skip.arg)}\b""").containsMatchIn(entryText)

    /**
     * The arguments that go after [command]'s own: [skip]'s argument for a start when the user turned it [on] and the
     * version [supports] it, else none.
     */
    fun extraArgs(skip: WindowSkip?, command: ScriptCommandSpec, on: Boolean, supports: Boolean): List<String> =
        if (skip != null && command.isStart && on && supports) listOf(skip.arg) else emptyList()

    /** [conf], a version's settings text, turns the window off for every start (`WINDOW=off`). */
    fun offInSettings(skip: WindowSkip?, conf: String?): Boolean =
        skip != null && conf != null && ConfEditor.value(conf, skip.confKey) == skip.confOff
}
