package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.SnapshotGames
import jr.brian.thorsm.data.snapshots.SnapshotReason
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.gamepadActions
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.EmulatorIcon
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.emulatorName
import jr.brian.thorsm.ui.tools.formatBytes
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * An emulator in the browser: its icon and name over how many snapshots it has and when the newest was taken. A or a
 * tap opens its snapshots; Left goes back to the rail.
 */
@Composable
fun EmulatorSnapshotsRow(
    emulator: SnapshotEmulator,
    onOpen: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    BrowserRow(onOpen, onFocused, onLeaveLeft, tall = true, modifier) {
        EmulatorIcon(emulator.emulator)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xxs)) {
            Text(emulatorName(emulator.emulator), style = ThorSmTheme.type.subtitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                pluralStringResource(R.plurals.snapshots_emulator_row, emulator.snapshots.size, emulator.snapshots.size, takenAt(emulator.newest)),
                style = ThorSmTheme.type.caption,
                color = colors.textSecondary,
            )
        }
        // Decorative: the row opens a list, which its title says.
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary)
    }
}

/**
 * One snapshot: when it was taken, its badges and its size. With [twoLines] (no bottom screen for the details) a
 * second line says how many files, the emulator's version and the games. A or a tap asks to restore it; X copies one
 * of its games' save to another app ([onCopy], PC apps only); Select exports it ([onExport]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SnapshotRow(
    emulator: SnapshotEmulator,
    snapshot: Snapshot,
    twoLines: Boolean,
    onRestore: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    onCopy: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val actions = (if (onCopy != null || onExport != null) Modifier.gamepadActions(onX = onCopy, onSelect = onExport) else Modifier)
        .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
    BrowserRow(onRestore, onFocused, onLeaveLeft, tall = twoLines, modifier.then(actions)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xxs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(takenAt(snapshot), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
                SnapshotBadges(snapshot)
            }
            if (twoLines) {
                Text(
                    stringResource(R.string.snapshots_row_detail, filesAndVersion(snapshot), contentsText(emulator, snapshot)),
                    style = ThorSmTheme.type.caption,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(formatBytes(snapshot.bytes), style = ThorSmTheme.type.label, color = colors.textSecondary)
    }
}

/** A focusable list row with the app's focus ring; [tall] rows have room for a second line. */
@Composable
internal fun BrowserRow(
    onActivate: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    tall: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    val shape = ThorSmTheme.shapes.control
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (tall) spacing.listRowHeight else spacing.touchTarget)
            .thorFocus(focused.value, shape)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .onKeyEvent { e ->
                if (e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown) {
                    onLeaveLeft()
                    true
                } else {
                    false
                }
            }
            .focusControl(focused, onActivate)
            .onTap(onTap = onActivate)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
        content = content,
    )
}

/**
 * Imported, Pre-restore, Pre-move, Pre-sync, Close, Interval and States, the ones that apply. A manual snapshot has no reason
 * badge; an imported one shows Imported in its place (its reason was the other device's).
 */
@Composable
fun SnapshotBadges(snapshot: Snapshot, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val reason = when {
        snapshot.imported -> R.string.snapshots_badge_imported to colors.accent
        snapshot.preRestore -> R.string.snapshots_badge_prerestore to colors.warning
        snapshot.preMove -> R.string.snapshots_badge_premove to colors.warning
        snapshot.preSync -> R.string.snapshots_badge_presync to colors.warning
        snapshot.reason == SnapshotReason.CLOSE -> R.string.snapshots_badge_close to colors.textSecondary
        snapshot.reason == SnapshotReason.INTERVAL -> R.string.snapshots_badge_interval to colors.textSecondary
        else -> null
    }
    if (reason == null && !snapshot.states) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
        reason?.let { (label, color) -> StatusPill(stringResource(label), color) }
        if (snapshot.states) StatusPill(stringResource(R.string.snapshots_badge_states), colors.accent)
    }
}

/** When [snapshot] was taken, as a date and time; "Unknown time" when SaveScript didn't know. */
@Composable
fun takenAt(snapshot: Snapshot?): String =
    snapshot?.takeIf { it.time > 0 }?.let { formatDateTime(localTime(it.time)) } ?: stringResource(R.string.snapshots_unknown_time)

/** [seconds] since 1970 in this device's time zone. */
fun localTime(seconds: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(seconds), ZoneId.systemDefault())

/** "186 files", with "Version 2609b" after it when the version is known. */
@Composable
fun filesAndVersion(snapshot: Snapshot): String {
    val files = pluralStringResource(R.plurals.snapshots_files, snapshot.files.toQuantity(), snapshot.files)
    val version = snapshot.emulatorVersion ?: return files
    return stringResource(R.string.snapshots_row_detail, files, stringResource(R.string.snapshots_version, version))
}

/** The games [snapshot] holds, by name: "Mario Kart Wii, Shared system data", everything, or not recorded. */
@Composable
fun contentsText(emulator: SnapshotEmulator, snapshot: Snapshot): String = when (val contents = emulator.contentsOf(snapshot)) {
    SnapshotContents.Unknown -> stringResource(R.string.snapshots_games_unknown)
    SnapshotContents.Everything -> stringResource(R.string.snapshots_games_everything, emulatorName(emulator.emulator))
    is SnapshotContents.Games -> {
        val shared = stringResource(R.string.games_shared)
        contents.games.joinToString(stringResource(R.string.snapshots_games_separator)) { if (it.shared) shared else it.name ?: it.key }
    }
}

/** A count for a plural, which takes an Int. */
fun Long.toQuantity(): Int = coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

/** Sample snapshots for @Preview functions only. */
internal object PreviewSnapshots {
    private const val NOW_S = 1_796_874_045L
    private const val HOUR_S = 3_600L
    private const val DAY_S = 86_400L

    private val dolphin = WatchedEmulator("dolphin", "org.dolphinemu.dolphinemu", "Dolphin")

    val snapshots = listOf(
        Snapshot("dolphin", "2026-12-09_224045-prerestore", NOW_S, 28_648_292, 186, "2609b", states = false, SnapshotReason.PRERESTORE, SnapshotGames.Everything),
        Snapshot(
            "dolphin", "2026-12-09_222144", NOW_S - HOUR_S, 28_648_292, 186, "2609b", states = false, SnapshotReason.MANUAL,
            SnapshotGames.Chosen(listOf("_shared", "RMCE", "SMNE", "STKE")),
        ),
        Snapshot("dolphin", "2026-12-08_190210", NOW_S - DAY_S, 2_996_896, 12, "2609b", states = true, SnapshotReason.CLOSE, SnapshotGames.Chosen(listOf("RMCE"))),
        Snapshot("dolphin", "2026-12-07_181502", NOW_S - 2 * DAY_S, 3_046_120, 14, null, states = false, SnapshotReason.INTERVAL, SnapshotGames.Chosen(listOf("SMNE", "W3FE"))),
        Snapshot("dolphin", "2026-12-01_120000", NOW_S - 8 * DAY_S, 2_048, 2, null, states = false),
        Snapshot(
            "dolphin", "2026-11-28_201000-imported", NOW_S - 11 * DAY_S, 1_536_000, 6, "2603", states = true, SnapshotReason.IMPORTED,
            SnapshotGames.Chosen(listOf("RMCE")),
        ),
    )

    val emulator = SnapshotEmulator(
        dolphin,
        snapshots,
        gameNames = mapOf("RMCE" to "Mario Kart Wii", "SMNE" to "New Super Mario Bros. Wii", "STKE" to "TATSUNOKO VS. CAPCOM"),
        sharedKey = "_shared",
    )

    val emulators = listOf(
        SnapshotEmulator(WatchedEmulator("bananative", "dev.bananative.android", null), snapshots.take(1).map { it.copy(emulator = "bananative") }),
        emulator,
        SnapshotEmulator(PreviewData.emulators[2], snapshots.drop(2).map { it.copy(emulator = "ppsspp") }),
    )
}

@ThemePreviews
@Composable
private fun SnapshotRowsPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
            EmulatorSnapshotsRow(PreviewSnapshots.emulator, onOpen = {}, onFocused = {}, onLeaveLeft = {})
            PreviewSnapshots.snapshots.forEachIndexed { i, snapshot ->
                SnapshotRow(PreviewSnapshots.emulator, snapshot, twoLines = i % 2 == 0, onRestore = {}, onFocused = {}, onLeaveLeft = {})
            }
        }
    }
}
