package jr.brian.thorsm.ui.tools.sync

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.sync.SyncMember
import jr.brian.thorsm.ui.tools.WatchedEmulator

/** Previews only: the Switch 2 pair, a few linked games in each state, and the editor's steps. */
internal object PreviewSync {
    private const val NOW = 1_797_000_000L
    private const val HOUR = 3_600L
    private const val MB = 1024L * 1024L
    const val SCRIPT = "SaveScript"
    const val CONF = "savescript.conf"
    private const val PRESYNC = "2026-12-16_201500-presync"

    val banana = WatchedEmulator("bananative", "dev.bananative.android", "Banana Native")
    val asterwake = WatchedEmulator("asterwake", "dev.asterwake.android", "Asterwake")
    private val asterwakeMissing = asterwake.copy(label = null)
    val apps = listOf(banana, asterwake)

    val rows = listOf(
        SyncGroupRow(
            "g1", "0400C3F00006E000", "Mario Kart World", apps, SyncRowStatus.IN_SYNC, paused = false, NOW - HOUR, "bananative", "asterwake",
            undo = "asterwake" to PRESYNC,
        ),
        SyncGroupRow("g2", "0100A3D008C5C000", "Donkey Kong Bananza", apps, SyncRowStatus.NEEDS_LOOK, paused = false, NOW - 9 * HOUR, "asterwake", "bananative"),
        SyncGroupRow("g3", "01006A800016E000", "Super Smash Bros. Ultimate", apps, SyncRowStatus.WAITING, paused = false),
        SyncGroupRow("g4", "0100F2C0115B6000", "Zelda: Tears of the Kingdom", apps, SyncRowStatus.PAUSED, paused = true, NOW - 48 * HOUR, "asterwake", "bananative"),
    )

    val conflictSaves = listOf(
        SyncMember("bananative", "0100A3D008C5C000", installed = true, NOW - 9 * HOUR, 2 * MB, changedSinceSync = true),
        SyncMember("asterwake", "0100A3D008C5C000", installed = true, NOW - HOUR, 2 * MB + MB / 4, changedSinceSync = true),
    )

    val state = SyncUiState(available = true, folder = "v0.1.11", supported = true, watcherRunning = true, apps = apps, groups = rows)
    val failedRow = SyncGroupRow(
        "g5", "0100152000022000", "Mario Kart 8 Deluxe", apps, SyncRowStatus.FAILED, paused = false,
        reason = "not enough free space", retrySource = "bananative",
    )
    /** The Mario Kart World incident: Asterwake's fresh 1.4 MB save held next to Banana Native's full 10 MB one. */
    val shrinkRow = SyncGroupRow(
        "g6", "0400C3F00006E000", "Mario Kart World", apps, SyncRowStatus.NEEDS_LOOK, paused = false, NOW - 120 * HOUR, "bananative", "asterwake",
        saves = listOf(
            SyncMember("bananative", "0400C3F00006E000", installed = true, NOW - 120 * HOUR, 10 * MB, changedSinceSync = false),
            SyncMember("asterwake", "0400C3F00006E000", installed = true, NOW - HOUR, MB + 2 * MB / 5, changedSinceSync = true),
        ),
        knownReason = SyncReason.SHRINK,
        smallerApp = "asterwake",
    )
    val withMessage = state.copy(groups = rows.take(1) + failedRow, message = UiText.Res(R.string.sync_needs_root), linked = "g1")
    val empty = state.copy(groups = emptyList())
    val tooOld = empty.copy(supported = false)
    val appMissing = empty.copy(apps = listOf(banana, asterwakeMissing))
    val stopped = state.copy(groups = rows.take(1), watcherRunning = false, masterOn = false)

    private val mkw = SyncCandidate("0400C3F00006E000", "Mario Kart World", apps, listOf(SyncSide(banana, NOW - 2 * HOUR, 3 * MB)))
    private val dk = SyncCandidate(
        "0100A3D008C5C000", "Donkey Kong Bananza", apps,
        listOf(SyncSide(banana, NOW - 30 * HOUR, 2 * MB), SyncSide(asterwake, NOW - 3 * HOUR, 2 * MB)),
    )

    private val mkwBoth = SyncCandidate(
        "0400C3F00006E000", "Mario Kart World", apps,
        listOf(SyncSide(banana, NOW - 120 * HOUR, 10 * MB), SyncSide(asterwake, NOW - HOUR, MB + 2 * MB / 5)),
    )

    val editorGames = SyncEditor(loading = false, candidates = listOf(dk, mkw))
    val editorReviewOneSide = editorGames.copy(step = SyncStep.REVIEW, chosen = mkw.key, source = banana.id)
    val editorReviewBoth = editorGames.copy(step = SyncStep.REVIEW, chosen = dk.key)
    val editorReviewPicked = editorReviewBoth.copy(source = banana.id)
    val editorReviewShrink = SyncEditor(loading = false, candidates = listOf(mkwBoth), step = SyncStep.REVIEW, chosen = mkwBoth.key, source = asterwake.id)
    val editorReviewShrinkConfirmed = editorReviewShrink.copy(shrinkConfirmed = true)
    val editorEmpty = SyncEditor(loading = false)
}
