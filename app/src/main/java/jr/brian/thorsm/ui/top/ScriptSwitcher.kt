package jr.brian.thorsm.ui.top

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.OthersRunning
import jr.brian.thorsm.ui.components.StatusDot
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.othersRunningDescription
import jr.brian.thorsm.ui.components.runningLabel
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The script the screens show, at the top of the rail: its name and a dot for whether it runs, and "+N running" on the
 * caption line while [othersRunning] other scripts run. A opens the list of scripts ([ScriptSwitcherDialog]).
 */
@Composable
fun ScriptSwitcherPill(
    option: ScriptOption,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    othersRunning: Int = 0,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.control
    val focused = focusState()
    val status = runningLabel(option.running, option.stoppedUnexpectedly)
    val description = othersRunningDescription(othersRunning)
        ?.let { stringResource(R.string.switcher_pill_description_others, option.name, status, it) }
        ?: stringResource(R.string.switcher_pill_description, option.name, status)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.railSwitcherHeight)
            .clip(shape)
            .background(if (focused.value) colors.accentSoft else colors.surface)
            .border(
                width = if (focused.value) spacing.focusRing else spacing.border,
                color = if (focused.value) colors.focusRing else colors.border,
                shape = shape,
            )
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            }
            .focusControl(focused, onOpen)
            .onTap(onTap = onOpen)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        StatusDot(option.running, stoppedUnexpectedly = option.stoppedUnexpectedly)
        Column(Modifier.weight(1f)) {
            SwitcherCaption(othersRunning)
            Text(
                option.name,
                style = ThorSmTheme.type.subtitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Filled.UnfoldMore, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(spacing.xl))
    }
}

/** "Script", and "+N running" next to it, or under it when a large font leaves no room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwitcherCaption(othersRunning: Int) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.switcher_label), style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textTertiary)
        OthersRunning(othersRunning)
    }
}

/**
 * The scripts to pick from. Focus starts on the current one; A picks, B / Back closes. [options] are keyed by id.
 */
@Composable
fun ScriptSwitcherDialog(
    options: List<ScriptOption>,
    activeId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Dialog(onDismissRequest = onDismiss) {
        ScriptSwitcherList(options, activeId, onSelect, modifier)
    }
}

@Composable
private fun ScriptSwitcherList(
    options: List<ScriptOption>,
    activeId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.dialog
    val currentFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { currentFocus.requestFocus() } }
    Column(
        modifier
            .widthIn(max = spacing.dialogWidth)
            .background(colors.surface, shape)
            .border(spacing.border, colors.border, shape)
            .padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(stringResource(R.string.switcher_title), style = ThorSmTheme.type.title, color = colors.textPrimary)
        LazyColumn(
            Modifier.heightIn(max = spacing.pickerDialogMaxHeight),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            items(options, key = { it.id }) { option ->
                val current = option.id == activeId
                ScriptRow(
                    option = option,
                    current = current,
                    onSelect = { onSelect(option.id) },
                    modifier = if (current) Modifier.focusRequester(currentFocus) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun ScriptRow(option: ScriptOption, current: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.control
    val focused = focusState()
    val description = stringResource(R.string.switcher_row_description, option.name, runningLabel(option.running, option.stoppedUnexpectedly))
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.listRowHeight)
            .clip(shape)
            .background(if (current) colors.accentSoft else colors.surface)
            .border(
                width = if (focused.value) spacing.focusRing else spacing.border,
                color = when {
                    focused.value -> colors.focusRing
                    current -> colors.accent
                    else -> colors.border
                },
                shape = shape,
            )
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                selected = current
            }
            .focusControl(focused, onSelect)
            .onTap(onTap = onSelect)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        StatusDot(option.running, stoppedUnexpectedly = option.stoppedUnexpectedly)
        Text(
            option.name,
            style = ThorSmTheme.type.subtitle,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (current) StatusPill(stringResource(R.string.switcher_current), colors.accent)
    }
}

private val PREVIEW_OPTIONS = listOf(
    ScriptOption("aynramscript", "AynRamScript", running = true),
    ScriptOption("otherscript", "OtherScript", running = false),
    ScriptOption("thirdscript", "A script with a very long name", running = null),
)

@ThemePreviews
@Composable
private fun ScriptSwitcherPillPreview() {
    PreviewSurface {
        Column(Modifier.widthIn(max = ThorSmTheme.spacing.railWidth), verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            PREVIEW_OPTIONS.forEach { ScriptSwitcherPill(it, onOpen = {}) }
            ScriptSwitcherPill(PREVIEW_OPTIONS.first(), onOpen = {}, othersRunning = 1)
        }
    }
}

@ThemePreviews
@Composable
private fun ScriptSwitcherDialogPreview() {
    PreviewSurface {
        ScriptSwitcherList(PREVIEW_OPTIONS.take(2), activeId = "aynramscript", onSelect = {})
    }
}

@ThemePreviews
@Composable
private fun ScriptSwitcherDialogThreePreview() {
    PreviewSurface {
        ScriptSwitcherList(PREVIEW_OPTIONS, activeId = "otherscript", onSelect = {})
    }
}
