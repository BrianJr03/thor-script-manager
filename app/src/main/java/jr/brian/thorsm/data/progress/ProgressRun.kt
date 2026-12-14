package jr.brian.thorsm.data.progress

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.StatusOutcome
import jr.brian.thorsm.data.StatusWarning
import jr.brian.thorsm.data.script.StatusFile

/** How a long run ended. */
sealed interface RunEnd {
    /** It went through; [status] is its status line, when it wrote one. */
    data class Done(val status: String?) : RunEnd

    /** It ended with an error; [reason] is SaveScript's status line, or what ThorSM saw. */
    data class Failed(val reason: UiText) : RunEnd

    /** It was stopped by a signal before it finished. */
    data object Stopped : RunEnd

    /** Its process is gone without a last line: it was killed. */
    data object Killed : RunEnd

    /** Another snapshot, restore or backup held SaveScript's lock, so it never started; [reason] is its status line. */
    data class Refused(val reason: UiText) : RunEnd

    /** Nothing new came for so long that it counts as stopped. */
    data object NoAnswer : RunEnd

    /** Why it didn't go through, for the screens; null when it did. */
    val failure: UiText?
        get() = when (this) {
            is Done -> null
            is Failed -> reason
            is Refused -> reason
            Stopped -> UiText.Res(R.string.progress_end_stopped)
            Killed -> UiText.Res(R.string.progress_end_killed)
            NoAnswer -> UiText.Res(R.string.progress_end_no_answer)
        }
}

/**
 * One long run ThorSM started, or found running: [command] in [folder] on [subject] (an emulator or a package, null
 * until known), its last [progress] reading, the first reading of the current stretch that had done something
 * ([first], for the time left), and once it ended its [end] and when ([endedAtMs]).
 */
data class ProgressRun(
    val folder: String,
    val command: RunCommand,
    val subject: String?,
    /** Seconds since 1970 when ThorSM started it, or when it was found running. */
    val startedAt: Long,
    val progress: RunProgress? = null,
    val first: RunProgress? = null,
    val end: RunEnd? = null,
    /** Milliseconds since 1970 when ThorSM saw it end. */
    val endedAtMs: Long? = null,
    /** Found already going (ThorSM was reopened), so [startedAt] is only when it was found. */
    val resumed: Boolean = false,
    /** The run ThorSM started that was refused because this one held SaveScript's lock ([RunTracker.followInstead]). */
    val insteadOf: ProgressRun? = null,
) {
    val running: Boolean get() = end == null

    /** What it runs on: the progress' subject once SaveScript names it, else the one it was started for. */
    val shownSubject: String? get() = progress?.subject ?: subject

    /** About how many seconds are left; null until the speed is known. */
    val secondsLeft: Long?
        get() {
            val last = progress ?: return null
            val from = first ?: return null
            return if (last.finished) null else RunEta.secondsLeft(from, last)
        }

    /** With a new reading: the stretch's first reading is kept while the same count goes on. */
    fun withProgress(next: RunProgress): ProgressRun {
        val keep = first?.takeIf { it.sameStretch(next) }
        return copy(progress = next, first = keep ?: next.takeIf { it.done > 0 })
    }
}

/** The run's steps, kept pure so they can be tested without a device. */
object RunTracker {
    /** The seconds ThorSM's start and SaveScript's `date +%s` may differ by. */
    const val CLOCK_SLACK_S = 5L

    /** The generic form of a refusal: `savescript_ctl.sh refused: why`. */
    private const val REFUSED = "refused:"

    /**
     * [progress] is a reading of [run]: the same command, written at or after its start, and by the process it
     * follows once it has one. An older run's line, or another command's, is not.
     */
    fun belongs(run: ProgressRun, progress: RunProgress): Boolean =
        progress.command == run.command &&
            progress.time >= run.startedAt - CLOCK_SLACK_S &&
            (run.progress == null || run.progress.pid == progress.pid)

    /**
     * The run to follow instead when [run] was refused ([end]) because another one held SaveScript's lock: the one
     * [progress] shows going (no last line, another process), found as if ThorSM had been reopened. Null when [end]
     * isn't a refusal or nothing else runs, so the refusal shows.
     */
    fun followInstead(run: ProgressRun, end: RunEnd, progress: RunProgress?): ProgressRun? {
        if (end !is RunEnd.Refused || progress == null || progress.finished || progress.pid == run.progress?.pid) return null
        val refused = run.copy(end = end, insteadOf = null)
        return ProgressRun(run.folder, progress.command, progress.subject, progress.time, resumed = true, insteadOf = refused).withProgress(progress)
    }

    /** [status], when SaveScript wrote it after [baseline] about [command]; null otherwise. */
    fun freshStatus(status: StatusFile?, baseline: StatusFile?, command: RunCommand): StatusFile? =
        status?.takeIf { it.time != null && it.time != baseline?.time && (it.state.startsWith(command.word) || REFUSED in it.state) }

    /**
     * How [run] ended, from its last reading, a [status] line written for it since it started ([freshStatus]),
     * whether its process is [alive] (null: not checked), and whether it [stalled]. Null while it runs.
     *
     * Once a reading of the run is in, only the progress file says when it ends: its last line, or its process gone
     * without one. Before that, a status line says it was refused or failed before it started.
     */
    fun endOf(run: ProgressRun, status: StatusFile?, alive: Boolean?, stalled: Boolean): RunEnd? {
        val progress = run.progress
        val state = status?.state
        return when {
            progress != null && progress.finished -> when {
                progress.succeeded -> RunEnd.Done(progress.message ?: state)
                progress.stopped -> RunEnd.Stopped
                else -> RunEnd.Failed(UiText.Raw(progress.message ?: state ?: progress.phase))
            }
            progress != null && alive == false -> RunEnd.Killed
            progress == null && state != null -> when {
                StatusOutcome.warningOf(state) == StatusWarning.BUSY && !StatusOutcome.isFailure(state) -> RunEnd.Refused(UiText.Raw(state))
                StatusOutcome.isFailure(state) -> RunEnd.Failed(UiText.Raw(state))
                else -> RunEnd.Done(state)
            }
            stalled -> RunEnd.NoAnswer
            else -> null
        }
    }
}
