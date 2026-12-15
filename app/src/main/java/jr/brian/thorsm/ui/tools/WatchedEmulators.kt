package jr.brian.thorsm.ui.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.gamepadActions
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.theme.NarrowPanePreviews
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
        chipFocus[back]?.requestFocusOrLog(TAG) { "the emulator chip $back" }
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
                                modifier = Modifier
                                    .testTag(ToolsTags.emulatorChip(emulator.id))
                                    .focusRequester(chipFocus.getOrPut(emulator.id) { FocusRequester() }),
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
            stringResource(R.string.tools_emulators_open), onOpen, Modifier.testTag(ToolsTags.OPEN_EMULATORS),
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
    val focused = focusState()
    val prompt = games.needsChoice(emulator)
    Row(
        modifier
            .heightIn(min = spacing.touchTarget)
            .thorFocus(focused.value, ThorSmTheme.shapes.control, restingBorder = if (prompt) colors.warning else colors.border)
            .focusControl(focused, onOpen)
            .onTap(onTap = onOpen)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        AppIcon(emulator.packageName)
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(emulatorName(emulator), style = ThorSmTheme.type.body, color = colors.textPrimary)
                if (games.states[emulator.id]?.pc == true) PcPill()
            }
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
    val warns = summary !is GamesSummary.BackingUp
    Text(
        gamesSummaryText(summary),
        style = if (warns) ThorSmTheme.type.subtitle else ThorSmTheme.type.body,
        color = if (warns) ThorSmTheme.colors.warning else ThorSmTheme.colors.textSecondary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * Picks the emulators the script backs up, replacing the pane. Every emulator in the settings file, installed ones
 * first. Save writes the enabled line and closes; Cancel or B closes without writing. Focus starts on Cancel and
 * moves to the first emulator once the list is in, unless the user moved off it; Start goes back up to Save.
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
    val entry = rememberListEntryFocus()
    val saveButton = remember { FocusRequester() }
    val gamesButtons = remember { mutableMapOf<String, FocusRequester>() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // Not turned off while saving (the view model ignores a second Save), so a failed save keeps focus on it.
    val saveEnabled = !picker.loading && picker.selected.isNotEmpty()
    val focusBack = games?.focusBack
    BackHandler { onIntent(ToolsIntent.CloseEmulators) }
    // Back from a games picker, focus goes to that emulator's Games button instead.
    ListEntryFocusEffect(entry, hasRows = !picker.loading && picker.emulators.isNotEmpty(), logTag = TAG, active = focusBack == null)
    LaunchedEffect(focusBack) {
        if (focusBack == null) return@LaunchedEffect
        // The buttons are composed in their row's layout pass (it checks the pane's width), after this first runs.
        withFrameNanos { }
        gamesButtons[focusBack]?.requestFocusOrLog(TAG) { "the Games button of $focusBack" }
        onIntent(ToolsIntent.GamesFocusReturned)
    }
    val startToSave = Modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.ButtonStart || picker.loading) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) {
            scope.launch {
                scroll.animateScrollTo(0, motion.standard())
                // Save can't take focus while nothing is chosen.
                (if (saveEnabled) saveButton else entry.waiting).requestFocusOrLog(TAG) {
                    if (saveEnabled) "the emulators picker's Save button" else "the emulators picker's Close button"
                }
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
                stringResource(R.string.action_save), { onIntent(ToolsIntent.SaveEmulators) }, Modifier.testTag(ToolsTags.EMULATORS_SAVE),
                kind = ButtonKind.Primary, enabled = saveEnabled, focusRequester = saveButton,
            )
            ThorButton(
                stringResource(R.string.action_cancel), { onIntent(ToolsIntent.CloseEmulators) },
                entry.waitingModifier.testTag(ToolsTags.EMULATORS_CANCEL), focusRequester = entry.waiting,
            )
        }
        PickerNotes(picker)
        picker.emulators.forEachIndexed { index, emulator ->
            key(emulator.id) {
                val rowFocus = Modifier
                    .testTag(ToolsTags.emulator(emulator.id))
                    .then(if (index == 0) Modifier.focusRequester(entry.firstRow) else Modifier)
                val toggle = { onIntent(ToolsIntent.ToggleEmulator(emulator.id)) }
                PickerEmulator(
                    emulator, checked = emulator.id in picker.selected, onToggle = toggle, rowModifier = rowFocus,
                    games = games?.let {
                        PickerGames(
                            label = gamesButtonLabel(emulator, it),
                            onOpen = { onIntent(ToolsIntent.OpenGames(emulator.id)) },
                            focusRequester = gamesButtons.getOrPut(emulator.id) { FocusRequester() },
                            pc = it.states[emulator.id]?.pc == true,
                        )
                    },
                )
            }
        }
    }
}

/** An emulator's Games button in the picker: its label, what it opens, and the focus to come back to. */
private class PickerGames(val label: String, val onOpen: () -> Unit, val focusRequester: FocusRequester, val pc: Boolean)

/**
 * One emulator in the picker, with its Games button ([games]) beside the row when there's room. On a narrow pane (a
 * single screen with the control panel inline) or at a large font size the button goes under the row and the row's
 * tags go under the name, so the name keeps its width. Down then goes from the row to its button.
 */
@Composable
private fun PickerEmulator(
    emulator: WatchedEmulator,
    checked: Boolean,
    onToggle: () -> Unit,
    rowModifier: Modifier,
    games: PickerGames?,
    modifier: Modifier = Modifier,
) {
    val spacing = ThorSmTheme.spacing
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val roomy = maxWidth >= spacing.compactHeaderMinWidth && fontScale <= LARGE_FONT_SCALE
        if (games == null) {
            EmulatorRow(emulator, checked, onToggle, rowModifier, compact = !roomy)
            return@BoxWithConstraints
        }
        val row = @Composable { rowWidth: Modifier ->
            EmulatorRow(emulator, checked, onToggle, rowModifier.then(rowWidth), onGames = games.onOpen, pc = games.pc, compact = !roomy)
        }
        val button = @Composable {
            ThorButton(
                games.label, games.onOpen, Modifier.testTag(ToolsTags.emulatorGames(emulator.id)),
                focusRequester = games.focusRequester,
            )
        }
        if (roomy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                row(Modifier.weight(1f))
                button()
            }
        } else {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                row(Modifier)
                button()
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
 * toggles it; X opens its games ([onGames]) when there's a games choice. [pc] marks one that runs PC games. With
 * [compact] (a narrow pane or a large font size) the tags go under the name instead of after it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmulatorRow(
    emulator: WatchedEmulator,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onGames: (() -> Unit)? = null,
    pc: Boolean = false,
    compact: Boolean = false,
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
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(
                    emulatorName(emulator), style = ThorSmTheme.type.subtitle, color = colors.textPrimary,
                    maxLines = NAME_MAX_LINES, overflow = TextOverflow.Ellipsis,
                )
                Text(emulator.packageName, style = ThorSmTheme.type.mono, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (compact && (pc || !emulator.installed)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        EmulatorRowPills(emulator, pc)
                    }
                }
            }
            if (!compact) EmulatorRowPills(emulator, pc, Modifier.pillInRow())
        }
    }
}

/** An emulator row's tags: PC, and Not installed. */
@Composable
private fun EmulatorRowPills(emulator: WatchedEmulator, pc: Boolean, modifier: Modifier = Modifier) {
    if (pc) PcPill(modifier)
    if (!emulator.installed) StatusPill(stringResource(R.string.emulators_not_installed), ThorSmTheme.colors.textSecondary, modifier)
}

/** Marks an emulator that runs PC games (GameHub Lite, GameNative, DroidDeck). */
@Composable
private fun PcPill(modifier: Modifier = Modifier) {
    StatusPill(stringResource(R.string.games_pc), ThorSmTheme.colors.accent, modifier)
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
@NarrowPanePreviews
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
@NarrowPanePreviews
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

private const val NAME_MAX_LINES = 2

private const val TAG = "WatchedEmulators"
