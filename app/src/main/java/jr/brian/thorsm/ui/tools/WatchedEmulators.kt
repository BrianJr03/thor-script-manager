package jr.brian.thorsm.ui.tools

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.FocusCard
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.gamepadActions
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.SectionPane
import kotlinx.coroutines.launch

/**
 * The emulators the script backs up: each installed one by its app's icon and name, one that isn't installed by its
 * id in muted text. Then Choose emulators, and after a save the note that the script picks it up. Shown in Active and
 * in Tools for a script with a watch list. [emulators] is null until it has been read.
 *
 * With a games choice ([games]), each installed emulator opens its games picker and says how many games it backs up,
 * how many new ones it leaves out, or, in gold, that its games still have to be chosen. A line above the button sums
 * it up.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatchedEmulatorsCard(
    emulators: List<WatchedEmulator>?,
    scriptName: String,
    saved: Boolean,
    enabled: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    openButton: FocusRequester? = null,
    games: GamesOverview? = null,
    onGamesIntent: (ToolsIntent) -> Unit = {},
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val chipFocus = remember { mutableMapOf<String, FocusRequester>() }
    // Back from a games picker opened here: focus its emulator again.
    LaunchedEffect(games?.focusBack) {
        val back = games?.focusBack ?: return@LaunchedEffect
        chipFocus[back]?.let { runCatching { it.requestFocus() } }
        onGamesIntent(ToolsIntent.GamesFocusReturned)
    }
    ControlsCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.tools_emulators_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.tools_emulators_body, scriptName), style = ThorSmTheme.type.body, color = colors.textSecondary)
        when {
            emulators == null -> Unit
            emulators.isEmpty() -> {
                Text(stringResource(R.string.tools_emulators_none), style = ThorSmTheme.type.body, color = colors.textTertiary)
            }
            else -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(if (games == null) spacing.lg else spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                emulators.forEach { emulator ->
                    key(emulator.id) {
                        if (games != null && emulator.installed) {
                            EmulatorGamesChip(
                                emulator, games,
                                onOpen = { onGamesIntent(ToolsIntent.OpenGames(emulator.id)) },
                                modifier = Modifier.focusRequester(chipFocus.getOrPut(emulator.id) { FocusRequester() }),
                            )
                        } else {
                            EmulatorChip(emulator)
                        }
                    }
                }
            }
        }
        emulators?.let { games?.summary(it) }?.let { GamesSummaryLine(it) }
        ThorButton(
            stringResource(R.string.tools_emulators_open), onOpen,
            kind = ButtonKind.Primary, enabled = enabled, focusRequester = openButton,
        )
        if (saved) {
            Text(
                stringResource(R.string.tools_emulators_saved, scriptName),
                style = ThorSmTheme.type.body,
                color = colors.success,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** An installed emulator's icon and name, or the id of one that isn't installed, muted. Not focusable. */
@Composable
private fun EmulatorChip(emulator: WatchedEmulator, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    if (emulator.installed) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            AppIcon(emulator.packageName)
            Text(emulatorName(emulator), style = ThorSmTheme.type.body, color = colors.textPrimary)
        }
    } else {
        val description = stringResource(R.string.emulator_not_installed_description, emulator.id)
        // As tall as an icon, so it lines up with the installed ones in its row.
        Box(
            modifier
                .heightIn(min = spacing.appIcon)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text(emulator.id, style = ThorSmTheme.type.body, color = colors.textTertiary)
        }
    }
}

/**
 * An installed emulator on the card with a games choice: its icon and name over how its games are backed up. A or a
 * tap opens its games picker. Gold, with a gold border, while its games still have to be chosen.
 */
@Composable
private fun EmulatorGamesChip(emulator: WatchedEmulator, games: GamesOverview, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val focused = focusState()
    val prompt = games.needsChoice(emulator)
    val scale by animateFloatAsState(if (focused.value) motion.focusScale else 1f, motion.quick(), label = "gamesChipScale")
    val shape = ThorSmTheme.shapes.control
    Row(
        modifier
            .scale(scale)
            .heightIn(min = spacing.touchTarget)
            .clip(shape)
            .background(if (focused.value) colors.surfaceHigh else colors.surface)
            .border(
                width = if (focused.value || prompt) spacing.focusRing else spacing.border,
                color = when {
                    focused.value -> colors.focusRing
                    prompt -> colors.warning
                    else -> colors.border
                },
                shape = shape,
            )
            .focusControl(focused, onOpen)
            .onTap(onTap = onOpen)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        AppIcon(emulator.packageName)
        Column {
            Text(emulatorName(emulator), style = ThorSmTheme.type.body, color = colors.textPrimary)
            ChipGamesStatus(emulator, games, prompt)
        }
    }
}

/** Under an emulator's name on the card: Choose games, why it has nothing to back up, or its counts. */
@Composable
private fun ChipGamesStatus(emulator: WatchedEmulator, games: GamesOverview, prompt: Boolean) {
    val colors = ThorSmTheme.colors
    val caption = ThorSmTheme.type.caption
    val state = games.states[emulator.id]
    when {
        prompt -> Text(stringResource(R.string.games_choose), style = ThorSmTheme.type.label, color = colors.warning)
        state == null || !state.listed -> Unit
        state.scan == EmulatorScan.NOT_INSTALLED -> Text(stringResource(R.string.emulators_not_installed), style = caption, color = colors.textTertiary)
        state.scan == EmulatorScan.NO_FOLDER -> Text(stringResource(R.string.games_no_folder_short), style = caption, color = colors.textTertiary)
        else -> Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            Text(
                pluralStringResource(R.plurals.games_chip_count, state.total, games.tickedCount(emulator.id), state.total),
                style = caption,
                color = colors.textSecondary,
            )
            val newCount = if (state.noChoiceYet) 0 else state.newUntickedCount
            if (newCount > 0) {
                val description = pluralStringResource(R.plurals.games_new_not_backed_up, newCount, newCount)
                Text(
                    pluralStringResource(R.plurals.games_chip_new, newCount, newCount),
                    style = caption,
                    color = colors.warning,
                    modifier = Modifier.semantics { contentDescription = description },
                )
            }
            if (emulator.id in games.drafts) Text(stringResource(R.string.games_not_saved), style = caption, color = colors.warning)
        }
    }
}

/** The line above Choose emulators: gold when games have to be chosen or new ones aren't backed up. */
@Composable
private fun GamesSummaryLine(summary: GamesSummary) {
    val colors = ThorSmTheme.colors
    val (text, color) = when (summary) {
        is GamesSummary.Unchosen ->
            pluralStringResource(R.plurals.games_summary_unchosen, summary.emulators, summary.emulators) to colors.warning
        is GamesSummary.NewNotBackedUp ->
            pluralStringResource(R.plurals.games_new_not_backed_up, summary.games, summary.games) to colors.warning
        is GamesSummary.BackingUp ->
            pluralStringResource(R.plurals.games_summary_backing_up, summary.games, summary.games) to colors.textSecondary
    }
    val style = if (color == colors.warning) ThorSmTheme.type.subtitle else ThorSmTheme.type.body
    Text(text, style = style, color = color, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/**
 * Picks the emulators the script backs up, replacing the pane. Every emulator in the settings file, installed ones
 * first. Save writes the enabled line and closes; Cancel or B closes without writing. Focus starts on Cancel and
 * moves to the first emulator once the list is in; Start goes back up to Save.
 *
 * With a games choice ([games]), each row has a Games button (also X on the row) that opens the emulator's games
 * picker over this one; coming back keeps the ticks here and focuses that button again.
 */
@Composable
fun EmulatorsPickerPane(
    picker: EmulatorsPicker,
    onIntent: (ToolsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    games: GamesOverview? = null,
) {
    val colors = ThorSmTheme.colors
    val motion = ThorSmTheme.motion
    val cancelButton = remember { FocusRequester() }
    val saveButton = remember { FocusRequester() }
    val firstEmulator = remember { FocusRequester() }
    val gamesButtons = remember { mutableMapOf<String, FocusRequester>() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // Not turned off while saving (the view model ignores a second Save), so a failed save keeps focus on it.
    val saveEnabled = !picker.loading && picker.selected.isNotEmpty()
    val focusBack = games?.focusBack
    BackHandler { onIntent(ToolsIntent.CloseEmulators) }
    LaunchedEffect(Unit) { if (focusBack == null) runCatching { cancelButton.requestFocus() } }
    LaunchedEffect(picker.loading) {
        if (!picker.loading && picker.emulators.isNotEmpty() && focusBack == null) runCatching { firstEmulator.requestFocus() }
    }
    LaunchedEffect(focusBack) {
        if (focusBack == null) return@LaunchedEffect
        gamesButtons[focusBack]?.let { runCatching { it.requestFocus() } }
        onIntent(ToolsIntent.GamesFocusReturned)
    }
    val startToSave = Modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.ButtonStart || picker.loading) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) {
            scope.launch {
                scroll.animateScrollTo(0, motion.standard())
                // Save can't take focus while nothing is chosen.
                runCatching { (if (saveEnabled) saveButton else cancelButton).requestFocus() }
            }
        }
        true
    }
    val hints = listOfNotNull(
        GamepadHint(stringResource(R.string.glyph_start), stringResource(R.string.hint_to_save)),
        games?.let { GamepadHint(stringResource(R.string.glyph_x), stringResource(R.string.hint_games)) },
    )
    SectionPane(
        onLeaveLeft,
        sectionHints(*hints.toTypedArray()),
        modifier.then(startToSave),
        scroll = scroll,
    ) {
        SectionHeader(
            stringResource(R.string.emulators_title),
            subtitle = stringResource(R.string.emulators_subtitle, picker.key, picker.folder, picker.file),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            ThorButton(
                stringResource(R.string.action_save), { onIntent(ToolsIntent.SaveEmulators) },
                kind = ButtonKind.Primary, enabled = saveEnabled, focusRequester = saveButton,
            )
            ThorButton(stringResource(R.string.action_cancel), { onIntent(ToolsIntent.CloseEmulators) }, focusRequester = cancelButton)
        }
        PickerNotes(picker)
        picker.emulators.forEachIndexed { index, emulator ->
            key(emulator.id) {
                val rowFocus = if (index == 0) Modifier.focusRequester(firstEmulator) else Modifier
                val toggle = { onIntent(ToolsIntent.ToggleEmulator(emulator.id)) }
                if (games == null) {
                    EmulatorRow(emulator, checked = emulator.id in picker.selected, onToggle = toggle, modifier = rowFocus)
                } else {
                    val openGames = { onIntent(ToolsIntent.OpenGames(emulator.id)) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
                        EmulatorRow(
                            emulator, checked = emulator.id in picker.selected, onToggle = toggle,
                            modifier = rowFocus.weight(1f), onGames = openGames,
                        )
                        ThorButton(
                            gamesButtonLabel(emulator, games), openGames,
                            focusRequester = gamesButtons.getOrPut(emulator.id) { FocusRequester() },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The Games button on an emulator's row: its counts, a draft not saved yet, or Choose games before a first choice. Just
 * "Games" when SaveScript found nothing to list for it (not watched, not installed, no save folder).
 */
@Composable
private fun gamesButtonLabel(emulator: WatchedEmulator, games: GamesOverview): String {
    val state = games.states[emulator.id]
    val nothingFound = state?.scan != null && state.scan != EmulatorScan.SCANNED && state.total == 0
    return when {
        state == null || !state.listed || nothingFound -> stringResource(R.string.games_button)
        emulator.id in games.drafts -> stringResource(R.string.games_button_draft, games.tickedCount(emulator.id), state.total)
        games.needsChoice(emulator) -> stringResource(R.string.games_button_choose)
        else -> stringResource(R.string.games_button_count, games.tickedCount(emulator.id), state.total)
    }
}

/** Under the buttons: a save error, what Save does to a missing file, and why Save is off with nothing chosen. */
@Composable
private fun PickerNotes(picker: EmulatorsPicker) {
    val colors = ThorSmTheme.colors
    val body = ThorSmTheme.type.body
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    picker.error?.let { Text(it.resolve(), style = body, color = colors.danger, modifier = announced) }
    when {
        picker.loading -> Text(stringResource(R.string.emulators_loading, picker.file), style = body, color = colors.textSecondary)
        picker.emulators.isEmpty() -> Text(stringResource(R.string.emulators_empty, picker.file), style = body, color = colors.textSecondary)
        else -> {
            picker.createsFrom?.let { example ->
                Text(
                    stringResource(R.string.emulators_creates_conf, picker.file, example, picker.key),
                    style = body,
                    color = colors.textSecondary,
                )
            }
            if (picker.selected.isEmpty()) {
                Text(stringResource(R.string.emulators_pick_one), style = body, color = colors.warning, modifier = announced)
            }
        }
    }
}

/**
 * One emulator in the picker: its checkbox, icon, name (or id) and package, and a tag when it isn't installed. A
 * toggles it; X opens its games ([onGames]) when there's a games choice.
 */
@Composable
fun EmulatorRow(
    emulator: WatchedEmulator,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onGames: (() -> Unit)? = null,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val actions = onGames?.let { Modifier.gamepadActions(onX = it) } ?: Modifier
    FocusCard(onToggle, modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.then(actions), highlighted = checked) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            Icon(
                imageVector = if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                contentDescription = stringResource(if (checked) R.string.emulators_on else R.string.emulators_off),
                tint = if (checked) colors.ram else colors.textSecondary,
            )
            // Decorative when not installed: the Not installed tag says it.
            EmulatorIcon(emulator)
            Column(Modifier.weight(1f)) {
                Text(emulatorName(emulator), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
                Text(emulator.packageName, style = ThorSmTheme.type.mono, color = colors.textTertiary)
            }
            if (!emulator.installed) StatusPill(stringResource(R.string.emulators_not_installed), colors.textSecondary)
        }
    }
}

/** The emulator's name, with its id after it when another emulator in the list has the same name. */
@Composable
fun emulatorName(emulator: WatchedEmulator): String =
    if (emulator.showId) stringResource(R.string.emulator_name_with_id, emulator.name, emulator.id) else emulator.name

@ThemePreviews
@Composable
private fun WatchedEmulatorsCardPreview() {
    PreviewSurface {
        WatchedEmulatorsCard(
            emulators = PreviewData.emulators.filter { it.id in PreviewData.enabledEmulators },
            scriptName = PreviewData.SAVESCRIPT,
            saved = true,
            enabled = true,
            onOpen = {},
        )
    }
}

@ThemePreviews
@Composable
private fun WatchedEmulatorsCardEmptyPreview() {
    PreviewSurface {
        WatchedEmulatorsCard(emptyList(), PreviewData.SAVESCRIPT, saved = false, enabled = false, onOpen = {})
    }
}

@ThemePreviews
@Composable
private fun EmulatorsPickerPanePreview() {
    PreviewSurface {
        EmulatorsPickerPane(
            picker = EmulatorsPicker(
                folder = PreviewData.SAVESCRIPT_FOLDER,
                file = PreviewData.SAVESCRIPT_CONF,
                key = PreviewData.SAVESCRIPT_ENABLED,
                createsFrom = PreviewData.SAVESCRIPT_EXAMPLE,
                loading = false,
                emulators = PreviewData.emulators,
                selected = PreviewData.enabledEmulators,
                order = PreviewData.emulators.map { it.id },
            ),
            onIntent = {},
            onLeaveLeft = {},
        )
    }
}

/** Games for the preview emulators: PPSSPP chosen with new ones left out, RetroArch and NetherSX2 not chosen yet. */
private val previewGames = GamesOverview(
    states = mapOf(
        "ppsspp" to PreviewGames.state,
        "retroarch" to GamesState("retroarch", PreviewGames.rows.take(2), noChoiceYet = true, listed = true),
        "aethersx2" to GamesState("aethersx2", PreviewGames.rows.takeLast(1), noChoiceYet = true, listed = true),
        "lime3ds" to GamesState("lime3ds", listed = true, scan = EmulatorScan.NO_FOLDER),
    ),
    drafts = mapOf("ppsspp" to setOf("NPUH10091", "ULUS10041DATA00")),
)

@ThemePreviews
@Composable
private fun WatchedEmulatorsCardGamesPreview() {
    PreviewSurface {
        WatchedEmulatorsCard(
            emulators = PreviewData.emulators.filter { it.id in PreviewData.enabledEmulators },
            scriptName = PreviewData.SAVESCRIPT,
            saved = false,
            enabled = true,
            onOpen = {},
            games = previewGames,
        )
    }
}

@ThemePreviews
@Composable
private fun EmulatorsPickerPaneGamesPreview() {
    PreviewSurface {
        EmulatorsPickerPane(
            picker = EmulatorsPicker(
                folder = PreviewData.SAVESCRIPT_FOLDER,
                file = PreviewData.SAVESCRIPT_CONF,
                key = PreviewData.SAVESCRIPT_ENABLED,
                loading = false,
                emulators = PreviewData.emulators,
                selected = PreviewData.enabledEmulators,
                order = PreviewData.emulators.map { it.id },
            ),
            onIntent = {},
            onLeaveLeft = {},
            games = previewGames,
        )
    }
}

@ThemePreviews
@Composable
private fun EmulatorRowPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            PreviewData.emulators.take(PREVIEW_ROWS).forEach { emulator ->
                key(emulator.id) { EmulatorRow(emulator, checked = emulator.id in PreviewData.enabledEmulators, onToggle = {}) }
            }
        }
    }
}

private const val PREVIEW_ROWS = 3
