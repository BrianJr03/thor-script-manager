package jr.brian.thorsm.ui.progress

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.data.progress.ProgressUnit
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunEnd
import jr.brian.thorsm.data.progress.RunProgress

/**
 * The progress card: the [run], its subject's name ([label], null: the subject as SaveScript names it), how long it has
 * run, and app names for the packages SaveScript's words mention ([appNames]).
 */
data class RunCardUiState(
    val run: ProgressRun,
    val label: String? = null,
    /** Seconds since ThorSM started it; null when not known (a run found already going). */
    val elapsedSeconds: Long? = null,
    val appNames: Map<String, String> = emptyMap(),
)

/** When the bottom screen shows the card, and how it words SaveScript's reasons. */
object RunCard {
    /** A run that went through stays on the bottom screen this long after it ended. */
    const val LINGER_DONE_MS = 10_000L

    /** A run that didn't go through stays longer, so its reason can be read. */
    const val LINGER_FAILED_MS = 30_000L

    /** A status line's command word: `restore failed: `, `move: `, `savescript_ctl.sh refused: `. */
    private val COMMAND_PREFIX = Regex("""^[A-Za-z0-9_.]+(?: failed| refused)?:\s*""")

    /** How long [run] stays on the bottom screen once it ended. */
    fun lingerMs(run: ProgressRun): Long = if (run.end?.failure == null) LINGER_DONE_MS else LINGER_FAILED_MS

    /**
     * The card for [run] at [nowMs] (milliseconds since 1970), or null once it ended more than [lingerMs] ago. The time
     * it has run shows only for a run ThorSM started: one found going started earlier than ThorSM can tell.
     */
    fun of(run: ProgressRun?, label: String?, nowMs: Long, appNames: Map<String, String> = emptyMap()): RunCardUiState? {
        if (run == null) return null
        val endedAt = run.endedAtMs
        if (endedAt != null && nowMs - endedAt >= lingerMs(run)) return null
        val elapsed = (nowMs / MS_PER_S - run.startedAt).takeIf { it >= 0 && run.running && !run.resumed }
        return RunCardUiState(run, label, elapsed, appNames)
    }

    /** SaveScript's reason without its command word, starting with a capital: "Bad manifest". */
    fun reasonText(raw: String): String = raw.replaceFirst(COMMAND_PREFIX, "").replaceFirstChar { it.uppercaseChar() }

    private const val MS_PER_S = 1_000L
}

object RunProgressTags {
    const val CARD = "runProgressCard"
}

/** Light and dark previews at twice the font size. */
@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 620, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 620, fontScale = 2f)
annotation class LargeFontPreviews

/** Light and dark previews at the side panel's width, at twice the font size. */
@Preview(name = "Side panel light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 340, fontScale = 2f)
@Preview(name = "Side panel dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 340, fontScale = 2f)
annotation class SidePanelLargeFontPreviews

/** Previews only: runs at each stage. */
internal object PreviewRuns {
    private const val MB = 1024L * 1024L
    private const val NOW = 1_796_872_904L
    private const val PID = 4242

    private val restoreRun = ProgressRun(
        "v0.1.8", RunCommand.RESTORE, "dolphin", NOW,
        progress = RunProgress(NOW + 30, "0.1.8", PID, RunCommand.RESTORE, "dolphin", "2026-12-13_101500", "copy", 120, 410, ProgressUnit.FILES),
        first = RunProgress(NOW + 10, "0.1.8", PID, RunCommand.RESTORE, "dolphin", "2026-12-13_101500", "copy", 20, 410, ProgressUnit.FILES),
    )

    val restoring = RunCardUiState(restoreRun, "Dolphin", elapsedSeconds = 30)

    /** An app restore, in the backup it takes of the app first. */
    val restoringApp = RunCardUiState(
        ProgressRun(
            "v0.1.8", RunCommand.APP_RESTORE, "gamehub.lite", NOW,
            progress = RunProgress(
                NOW + 20, "0.1.8", PID, RunCommand.APP_RESTORE, "gamehub.lite", "2026-12-09_222144", "prebackup", 300 * MB, 1_200 * MB,
                message = "data",
            ),
        ),
        "GameHub Lite",
        elapsedSeconds = 20,
    )

    val backingUp = RunCardUiState(
        ProgressRun(
            "v0.1.8", RunCommand.NOW, null, NOW,
            progress = RunProgress(NOW + 8, "0.1.8", PID, RunCommand.NOW, "aethersx2", null, "compress", 96 * MB, 410 * MB, part = 2, parts = 5),
        ),
        "AetherSX2",
        elapsedSeconds = 8,
    )

    val done = RunCardUiState(
        ProgressRun("v0.1.8", RunCommand.NOW, null, NOW, end = RunEnd.Done("now: 2 backed up, 3 unchanged, 0 missing, 0 unstable, 0 failed")),
    )

    val refused = RunCardUiState(
        ProgressRun("v0.1.8", RunCommand.NOW, null, NOW, end = RunEnd.Refused(UiText.Raw("now: another snapshot is in progress"))),
    )

    val failed = RunCardUiState(
        restoreRun.copy(end = RunEnd.Failed(UiText.Raw("restore failed: the snapshot doesn't match its manifest"))),
        "Dolphin",
    )
}
