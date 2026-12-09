package jr.brian.thorsm.ui.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.FocusCard
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.SectionPane
import kotlinx.coroutines.launch

/**
 * The emulators the script backs up: each installed one by its app's icon and name, one that isn't installed by its
 * id in muted text. Then Choose emulators, and after a save the note that the script picks it up. Shown in Active and
 * in Tools for a script with a watch list. [emulators] is null until it has been read.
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
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    ControlsCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.tools_emulators_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.tools_emulators_body, scriptName), style = ThorSmTheme.type.body, color = colors.textSecondary)
        when {
            emulators == null -> Unit
            emulators.isEmpty() -> {
                Text(stringResource(R.string.tools_emulators_none), style = ThorSmTheme.type.body, color = colors.textTertiary)
            }
            else -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                emulators.forEach { emulator -> key(emulator.id) { EmulatorChip(emulator) } }
            }
        }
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
 * Picks the emulators the script backs up, replacing the pane. Every emulator in the settings file, installed ones
 * first. Save writes the enabled line and closes; Cancel or B closes without writing. Focus starts on Cancel and
 * moves to the first emulator once the list is in; Start goes back up to Save.
 */
@Composable
fun EmulatorsPickerPane(
    picker: EmulatorsPicker,
    onIntent: (ToolsIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val motion = ThorSmTheme.motion
    val cancelButton = remember { FocusRequester() }
    val saveButton = remember { FocusRequester() }
    val firstEmulator = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // Not turned off while saving (the view model ignores a second Save), so a failed save keeps focus on it.
    val saveEnabled = !picker.loading && picker.selected.isNotEmpty()
    BackHandler { onIntent(ToolsIntent.CloseEmulators) }
    LaunchedEffect(Unit) { runCatching { cancelButton.requestFocus() } }
    LaunchedEffect(picker.loading) {
        if (!picker.loading && picker.emulators.isNotEmpty()) runCatching { firstEmulator.requestFocus() }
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
    SectionPane(
        onLeaveLeft,
        sectionHints(GamepadHint(stringResource(R.string.glyph_start), stringResource(R.string.hint_to_save))),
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
                EmulatorRow(
                    emulator = emulator,
                    checked = emulator.id in picker.selected,
                    onToggle = { onIntent(ToolsIntent.ToggleEmulator(emulator.id)) },
                    modifier = if (index == 0) Modifier.focusRequester(firstEmulator) else Modifier,
                )
            }
        }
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

/** One emulator in the picker: its checkbox, icon, name (or id) and package, and a tag when it isn't installed. */
@Composable
fun EmulatorRow(emulator: WatchedEmulator, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    FocusCard(onToggle, modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, highlighted = checked) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            Icon(
                imageVector = if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                contentDescription = stringResource(if (checked) R.string.emulators_on else R.string.emulators_off),
                tint = if (checked) colors.ram else colors.textSecondary,
            )
            if (emulator.installed) {
                AppIcon(emulator.packageName)
            } else {
                Box(Modifier.size(spacing.appIcon), contentAlignment = Alignment.Center) {
                    // Decorative: the Not installed tag says it.
                    Icon(Icons.Outlined.SportsEsports, contentDescription = null, tint = colors.textTertiary)
                }
            }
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
private fun emulatorName(emulator: WatchedEmulator): String =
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
