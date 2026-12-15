package jr.brian.thorsm.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.data.games.GameKind
import jr.brian.thorsm.data.games.containerLabel
import jr.brian.thorsm.ui.BYTES_PER_KB
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.formatDate
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import java.time.Instant

/**
 * One game in the picker: its tick, its name (or its id in monospace), New and Whole card pills, and its size. With
 * [twoLines] (no bottom screen for the details) a second line says when it was played and its id. A or a tap ticks it;
 * Left goes back to the rail.
 */
@Composable
fun GameRowItem(
    row: GameRow,
    ticked: Boolean,
    showNew: Boolean,
    twoLines: Boolean,
    onToggle: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    val shape = ThorSmTheme.shapes.control
    val state = stringResource(if (ticked) R.string.games_ticked else R.string.games_unticked)
    Row(
        modifier
            .fillMaxWidth()
            // One line (details on the bottom screen): a touch target tall, so more games fit.
            .heightIn(min = if (twoLines) spacing.listRowHeight else spacing.touchTarget)
            .thorFocus(focused.value, shape, restingBorder = if (ticked) colors.ram else colors.border)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .onKeyEvent { e ->
                if (e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown) {
                    onLeaveLeft()
                    true
                } else {
                    false
                }
            }
            .focusControl(focused, onToggle)
            .semantics { stateDescription = state }
            .onTap(onTap = onToggle)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        // Decorative: the row's state description says whether it's ticked.
        Icon(
            imageVector = if (ticked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
            contentDescription = null,
            tint = if (ticked) colors.ram else colors.textSecondary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            GameName(row)
            if (twoLines) {
                secondLine(row)?.let {
                    Text(it, style = ThorSmTheme.type.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        GamePills(row, showNew, Modifier.pillInRow())
        if (!row.gone) Text(formatBytes(row.bytes), style = ThorSmTheme.type.label, color = colors.textSecondary)
    }
}

/**
 * A container's header in the picker: its name and how many of its [gameCount] games are ticked. Focusable; A or a
 * tap ticks every game in it, or unticks them all when they all are ([onToggle]). Left goes back to the rail.
 */
@Composable
fun ContainerHeader(
    label: String,
    gameCount: Int,
    tickedCount: Int,
    onToggle: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .thorFocus(focused.value, ThorSmTheme.shapes.control, restingBorder = colors.border)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .onKeyEvent { e ->
                if (e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown) {
                    onLeaveLeft()
                    true
                } else {
                    false
                }
            }
            .focusControl(focused, onToggle)
            .onTap(onTap = onToggle)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.games_container_header, label, tickedCount, gameCount),
            style = ThorSmTheme.type.label,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** What a container header says: its short name, or Own containers for the group of one-game containers. */
@Composable
fun containerHeaderLabel(group: ContainerGroup): String =
    if (group.own) stringResource(R.string.games_container_own) else (group.label ?: containerLabel(group.id)).resolve()

/** The row's title: Shared system data, the game's name, or its id in monospace when it has no name. */
@Composable
private fun GameName(row: GameRow) {
    val subtitle = ThorSmTheme.type.subtitle
    val style = if (row.shared || row.name != null) subtitle else subtitle.copy(fontFamily = ThorSmTheme.type.mono.fontFamily)
    val color = if (row.gone) ThorSmTheme.colors.textTertiary else ThorSmTheme.colors.textPrimary
    Text(gameTitle(row), style = style, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** What screens call the unit: Shared system data, its name, or its id. */
@Composable
fun gameTitle(row: GameRow): String = if (row.shared) stringResource(R.string.games_shared) else row.label

/**
 * "Played Dec 7, 2026", with the id after it when the title is a name, or a PC game's container instead ("Played
 * Dec 7, 2026 · Shared 1"); null when the time isn't known and there's no container to name.
 */
@Composable
private fun secondLine(row: GameRow): String? {
    val container = containerText(row)
    val played = playedDate(row) ?: return container
    if (container != null) return stringResource(R.string.games_played_with_container, played, container)
    return if (row.name != null && !row.shared) {
        stringResource(R.string.games_played_with_key, played, row.key)
    } else {
        stringResource(R.string.games_played, played)
    }
}

/** What a PC game's container is called ([GameRow.containerName], else from its id); null for every other kind. */
@Composable
fun containerText(row: GameRow): String? = row.container?.let { (row.containerName ?: containerLabel(it)).resolve() }

/** When the game was last played, as a date; null when the list has no time for it. */
fun playedDate(row: GameRow): String? = row.playedAtMillis.takeIf { it > 0 }?.let { formatDate(Instant.ofEpochMilli(it)) }

/** A size in bytes as "12 KB", "340 MB" or "1.2 GB". A save under 1 KB shows as 1 KB so it isn't 0; nothing is 0 KB. */
@Composable
fun formatBytes(bytes: Long): String = when {
    bytes >= BYTES_PER_GB -> stringResource(R.string.unit_gb, bytes / BYTES_PER_GB.toDouble())
    bytes >= BYTES_PER_MB -> stringResource(R.string.unit_mb, (bytes / BYTES_PER_MB).toInt())
    else -> stringResource(R.string.unit_kb, kilobytes(bytes))
}

/** [bytes] in whole KB, rounded up: 1 byte is 1 KB, and 0 is 0. */
fun kilobytes(bytes: Long): Int = ((bytes.coerceAtLeast(0) + BYTES_PER_KB - 1) / BYTES_PER_KB).toInt()

private const val BYTES_PER_MB = BYTES_PER_KB * 1024
private const val BYTES_PER_GB = BYTES_PER_MB * 1024

/** An emulator's app icon when it's installed, else a game controller. Decorative: its name is next to it. */
@Composable
fun EmulatorIcon(emulator: WatchedEmulator, modifier: Modifier = Modifier) {
    PackageIcon(emulator.packageName, emulator.installed, modifier)
}

/** [packageName]'s launcher icon when it's [installed]; a game controller in its place when it isn't. */
@Composable
fun PackageIcon(packageName: String, installed: Boolean, modifier: Modifier = Modifier) {
    if (installed) {
        AppIcon(packageName, modifier)
    } else {
        Box(modifier.size(ThorSmTheme.spacing.appIcon), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.SportsEsports, contentDescription = null, tint = ThorSmTheme.colors.textTertiary)
        }
    }
}

/** Sample games for @Preview functions only. */
internal object PreviewGames {
    private const val NOW_MS = 1_765_200_000_000L
    private const val DAY_MS = 86_400_000L
    private const val PSP = "/storage/emulated/0/PSP/SAVEDATA"

    val rows = listOf(
        GameRow("ULUS10041DATA00", GameKind.SAVE, "Daxter", 4_194_304, NOW_MS - DAY_MS, "$PSP/ULUS10041DATA00", new = true, ticked = false),
        GameRow("NPUH10091", GameKind.SAVE, "Patapon 3", 1_258_291, NOW_MS - 3 * DAY_MS, "$PSP/NPUH10091", new = false, ticked = true),
        GameRow(
            "ULJM05500GAME", GameKind.SAVE, "モンスターハンター ポータブル 2nd G", 9_437_184, NOW_MS - 9 * DAY_MS,
            "$PSP/ULJM05500GAME", new = false, ticked = true,
        ),
        GameRow("UCUS98632", GameKind.SAVE, null, 655_360, NOW_MS - 40 * DAY_MS, "$PSP/UCUS98632", new = false, ticked = false),
        GameRow("_shared", GameKind.SHARED, null, 2_048, NOW_MS - 2 * DAY_MS, "/storage/emulated/0/PSP/SYSTEM", new = false, ticked = true),
        GameRow(
            "Mcd001.ps2", GameKind.CARD, "Mcd001.ps2", 8_650_752, NOW_MS - 5 * DAY_MS,
            "/storage/emulated/0/Android/data/xyz.aethersx2.android/files/memcards/Mcd001.ps2", new = true, ticked = false,
        ),
    )

    val state = GamesState("ppsspp", rows, noChoiceYet = false, listed = true, listedAtMillis = NOW_MS)
    val emulator = PreviewData.emulators[2]

    private const val GAMEHUB = "/data/data/gamehub.lite/files/usr/home"

    /** GameHub Lite: three games in shared container 1, two in their own containers (one of them gone). */
    val pcRows = listOf(
        pcRow("containers/0", "Saved Games/Hollow Knight", "Hollow Knight", 18_432, 3, ticked = true),
        pcRow("containers/0", "AppData/Roaming/Balatro", "Balatro", 1_048_576, 1, ticked = true),
        pcRow("containers/0", "AppData/Roaming/Godot", "Godot", 90_112, 6, ticked = false, guessed = true),
        pcRow("virtual_containers/95662", "Documents/My Games/Watch_Dogs 2", "Watch_Dogs 2", 12_582_912, 9, ticked = true),
        pcRow("virtual_containers/2551", "AppData/Local/Rockstar Games", "Rockstar Games", 0, 0, ticked = true, guessed = true)
            .copy(path = "", playedAtMillis = 0, gone = true),
    )
    val pcState = GamesState("gamehub_lite", pc = true, rows = pcRows, noChoiceYet = false, listed = true, listedAtMillis = NOW_MS)
    val pcEmulator = WatchedEmulator("gamehub_lite", "gamehub.lite", "GameHub Lite")

    /** GameNative: every game has a container of its own. Its Steam game keeps a header; the custom game is under Own. */
    val gameNativeState = GamesState(
        "gamenative",
        pc = true,
        rows = listOf(
            pcRow("xuser-STEAM_2379780", "AppData/Roaming/Balatro", "Balatro", 27_648, 2, ticked = true),
            pcRow("xuser-CUSTOM_GAME_3", "Documents/My Games/Watch_Dogs 2", "Watch_Dogs 2", 68_608, 12, ticked = false),
        ),
        noChoiceYet = false,
        listed = true,
        listedAtMillis = NOW_MS,
    )
    val gameNativeEmulator = WatchedEmulator("gamenative", "app.gamenative", "GameNative")

    private fun pcRow(container: String, path: String, name: String, bytes: Long, daysAgo: Int, ticked: Boolean, guessed: Boolean = false) =
        GameRow(
            "$container:$path", GameKind.PC, name, bytes, NOW_MS - daysAgo * DAY_MS, "$GAMEHUB/$container/drive_c/users/steamuser/$path",
            new = false, ticked = ticked, container = container, guessed = guessed,
        )
}

@ThemePreviews
@Composable
private fun ContainerHeaderPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
            ContainerHeader("Shared 1", gameCount = 3, tickedCount = 2, onToggle = {}, onFocused = {}, onLeaveLeft = {})
            PreviewGames.pcRows.forEach { row ->
                GameRowItem(row, row.ticked, showNew = true, twoLines = true, onToggle = {}, onFocused = {}, onLeaveLeft = {})
            }
        }
    }
}

@ThemePreviews
@Composable
private fun GameRowItemPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
            PreviewGames.rows.forEachIndexed { i, row ->
                GameRowItem(row, row.ticked, showNew = true, twoLines = i % 2 == 0, onToggle = {}, onFocused = {}, onLeaveLeft = {})
            }
        }
    }
}
