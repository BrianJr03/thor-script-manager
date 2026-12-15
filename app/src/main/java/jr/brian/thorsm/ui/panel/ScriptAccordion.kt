package jr.brian.thorsm.ui.panel

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.active.RunningPill
import jr.brian.thorsm.ui.components.OthersRunning
import jr.brian.thorsm.ui.components.StatusDot
import jr.brian.thorsm.ui.components.othersRunningDescription
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.components.runningLabel
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.ScriptOption
import jr.brian.thorsm.ui.top.ScriptSwitcherIntent
import jr.brian.thorsm.ui.top.ScriptSwitcherUiState

/**
 * The bottom screen's scripts, in place of a header: one card with the shown script (its status, [detail], and how many
 * other scripts run) that opens into a row per script. A or a tap on the header opens and closes it, B closes it, and
 * picking a row shows that script on both screens and closes it. With one script there's nothing to pick: no chevron,
 * and it doesn't open. [compact] (a narrow side panel) moves "+N running" under the detail line.
 */
@Composable
fun ScriptAccordion(
    state: ScriptSwitcherUiState,
    detail: String?,
    onIntent: (ScriptSwitcherIntent) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val shape = ThorSmTheme.shapes.card
    val expanded = state.open
    val headerFocus = remember { FocusRequester() }
    var rowsFocused by remember { mutableStateOf(false) }

    // Closing with focus on a row hands it to the header, rather than to whatever Android picks once the row is gone.
    fun close(intent: ScriptSwitcherIntent) {
        val refocus = rowsFocused
        onIntent(intent)
        if (refocus) headerFocus.requestFocusOrLog(TAG) { "the script switcher's header" }
    }
    BackHandler(enabled = expanded) { close(ScriptSwitcherIntent.Close) }

    val border by animateColorAsState(if (expanded) colors.accent else colors.border, motion.standard(), label = "accordionBorder")
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(spacing.border, border, shape),
    ) {
        AccordionHeader(
            state = state,
            detail = detail,
            compact = compact,
            onToggle = { onIntent(ScriptSwitcherIntent.Toggle) },
            modifier = Modifier.focusRequester(headerFocus).testTag(PanelTags.SCRIPTS),
        )
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(motion.standard()) + fadeIn(motion.standard()),
            exit = shrinkVertically(motion.standard()) + fadeOut(motion.standard()),
        ) {
            Column(Modifier.onFocusChanged { rowsFocused = it.hasFocus }) {
                state.options.forEach { option ->
                    key(option.id) {
                        AccordionRow(
                            option = option,
                            current = option.id == state.activeId,
                            enabled = expanded,
                            onPick = { close(ScriptSwitcherIntent.Select(option.id)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccordionHeader(
    state: ScriptSwitcherUiState,
    detail: String?,
    compact: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val active = state.active
    val expandable = state.visible
    val expanded = state.open
    val focused = focusState()
    val chevron by animateFloatAsState(if (expanded) HALF_TURN else 0f, ThorSmTheme.motion.standard(), label = "accordionChevron")
    val stopped = active?.stoppedUnexpectedly == true
    val status = runningLabel(active?.running, stopped)
    val name = active?.name.orEmpty()
    val description = othersRunningDescription(state.othersRunning)
        ?.let { stringResource(R.string.panel_scripts_description_others, name, status, it) }
        ?: stringResource(R.string.switcher_row_description, name, status)
    val stateText = stringResource(if (expanded) R.string.panel_scripts_expanded else R.string.panel_scripts_collapsed)
    val interaction = if (expandable) {
        // The description goes inside the focus target, so the header's focus (and focus requests) stay visible to
        // accessibility services and tests.
        Modifier
            .focusControl(focused, onToggle)
            .onTap(onTap = onToggle)
            .clearAndSetSemantics {
                contentDescription = description
                stateDescription = stateText
                role = Role.Button
            }
    } else {
        Modifier.clearAndSetSemantics { contentDescription = description }
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.listRowHeight)
            // The card around it draws the resting border.
            .thorFocus(focused.value, ThorSmTheme.shapes.card, restingBorder = Color.Transparent)
            .then(interaction)
            .padding(horizontal = spacing.lg, vertical = spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        StatusDot(active?.running, stoppedUnexpectedly = stopped)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(name, style = ThorSmTheme.type.subtitle, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(detail, style = ThorSmTheme.type.caption, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (compact) OthersRunning(state.othersRunning)
        }
        if (!compact) OthersRunning(state.othersRunning)
        RunningPill(active?.running, Modifier.pillInRow(), stoppedUnexpectedly = stopped)
        if (expandable) {
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(spacing.xl)
                    .rotate(chevron),
            )
        }
    }
}

@Composable
private fun AccordionRow(
    option: ScriptOption,
    current: Boolean,
    enabled: Boolean,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.control
    val focused = focusState()
    val status = runningLabel(option.running, option.stoppedUnexpectedly)
    val row = stringResource(
        if (current) R.string.panel_script_row_showing else R.string.switcher_row_description,
        option.name,
        status,
    )
    val description = if (option.gamesToChoose) stringResource(R.string.panel_script_row_games, row) else row
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(spacing.border)
                .background(colors.border),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.listRowHeight)
                .testTag(PanelTags.script(option.id))
                // The separator above and the card around it mark the row at rest.
                .thorFocus(
                    focused.value,
                    shape,
                    selected = current,
                    selectedFill = colors.accentSoft,
                    restingBorder = Color.Transparent,
                )
                // Not focusable while the list closes, so the D-pad can't land on a row that's on its way out.
                .focusProperties { canFocus = enabled }
                .focusControl(focused) { if (enabled) onPick() }
                .onTap(enabled, onPick)
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                    selected = current
                }
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            StatusDot(option.running, stoppedUnexpectedly = option.stoppedUnexpectedly)
            ScriptNameAndVersion(option, Modifier.weight(1f))
            if (option.gamesToChoose) GamesToChooseMarker()
            if (current) {
                Text(stringResource(R.string.panel_script_showing), style = ThorSmTheme.type.label, color = colors.accentFocused)
            }
            RunningPill(option.running, Modifier.pillInRow(), stoppedUnexpectedly = option.stoppedUnexpectedly)
        }
    }
}

/** Gold "Choose games" on a script whose games need the user (SaveScript), as the Watched emulators card says it. */
@Composable
private fun GamesToChooseMarker(modifier: Modifier = Modifier) {
    Text(stringResource(R.string.games_choose), style = ThorSmTheme.type.label, color = ThorSmTheme.colors.warning, modifier = modifier)
}

/** The name, shortened when it doesn't fit, with the version right after it. */
@Composable
private fun ScriptNameAndVersion(option: ScriptOption, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        Text(
            option.name,
            style = ThorSmTheme.type.subtitle,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        option.version?.let { Text(it, style = ThorSmTheme.type.mono, color = colors.textSecondary, maxLines = 1) }
    }
}

private const val HALF_TURN = 180f
private const val TAG = "ScriptAccordion"

internal val PREVIEW_SCRIPTS = listOf(
    ScriptOption("aynramscript", "AynRamScript", running = true, version = "8.6-auto"),
    ScriptOption("savescript", "SaveScript", running = true, version = "v0.1.0"),
)

private const val PREVIEW_DETAIL = "8.6-auto · Mode: Plus · Autostart: On"

@ThemePreviews
@Composable
private fun ScriptAccordionCollapsedPreview() {
    PreviewSurface {
        ScriptAccordion(ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS), PREVIEW_DETAIL, onIntent = {})
    }
}

@ThemePreviews
@Composable
private fun ScriptAccordionExpandedPreview() {
    PreviewSurface {
        ScriptAccordion(ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS, open = true), PREVIEW_DETAIL, onIntent = {})
    }
}

@ThemePreviews
@Composable
private fun ScriptAccordionGamesToChoosePreview() {
    PreviewSurface {
        val scripts = listOf(PREVIEW_SCRIPTS[0], PREVIEW_SCRIPTS[1].copy(gamesToChoose = true))
        ScriptAccordion(ScriptSwitcherUiState("aynramscript", scripts, open = true), PREVIEW_DETAIL, onIntent = {})
    }
}

@ThemePreviews
@Composable
private fun ScriptAccordionUnknownPreview() {
    PreviewSurface {
        val scripts = listOf(
            PREVIEW_SCRIPTS[0].copy(running = false),
            PREVIEW_SCRIPTS[1].copy(running = false, stoppedUnexpectedly = true),
            ScriptOption("otherscript", "OtherScript", running = null),
        )
        ScriptAccordion(ScriptSwitcherUiState("aynramscript", scripts, open = true), PREVIEW_DETAIL, onIntent = {})
    }
}

@ThemePreviews
@Composable
private fun ScriptAccordionSingleScriptPreview() {
    PreviewSurface {
        ScriptAccordion(ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS.take(1)), PREVIEW_DETAIL, onIntent = {})
    }
}

@ThemePreviews
@Composable
private fun ScriptAccordionCompactPreview() {
    PreviewSurface {
        Box(Modifier.width(ThorSmTheme.spacing.sidePanelWidth)) {
            ScriptAccordion(ScriptSwitcherUiState("aynramscript", PREVIEW_SCRIPTS), PREVIEW_DETAIL, onIntent = {}, compact = true)
        }
    }
}
