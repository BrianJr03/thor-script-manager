package jr.brian.thorsm.ui.top

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The script the screens show, at the top of the rail: its name and a dot for whether it runs. A opens the list of
 * scripts ([ScriptSwitcherDialog]).
 */
@Composable
fun ScriptSwitcherPill(
    option: ScriptOption,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.control
    val focused = focusState()
    val description = stringResource(R.string.switcher_pill_description, option.name, runningLabel(option.running))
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
        StatusDot(option.running)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.switcher_label), style = ThorSmTheme.type.caption, color = colors.textTertiary)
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
    val description = stringResource(R.string.switcher_row_description, option.name, runningLabel(option.running))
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
        StatusDot(option.running)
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

/** Green while the script runs, gray when it's stopped, amber while that isn't known. Decorative: rows read it out. */
@Composable
private fun StatusDot(running: Boolean?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(ThorSmTheme.spacing.sm)
            .clip(ThorSmTheme.shapes.pill)
            .background(statusColor(running)),
    )
}

@Composable
private fun statusColor(running: Boolean?): Color = when (running) {
    true -> ThorSmTheme.colors.success
    false -> ThorSmTheme.colors.textTertiary
    null -> ThorSmTheme.colors.warning
}

@Composable
private fun runningLabel(running: Boolean?): String = stringResource(
    when (running) {
        true -> R.string.state_running
        false -> R.string.state_stopped
        null -> R.string.state_unknown
    },
)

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
