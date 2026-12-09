package jr.brian.thorsm.ui.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ScriptCommandSpec
import jr.brian.thorsm.ui.commandIcon
import jr.brian.thorsm.ui.commandLabel
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The panel's commands that don't fit its big buttons. Focus starts on the first; A runs one, B / Back closes.
 * [commands] are keyed by id.
 */
@Composable
fun MoreCommandsDialog(
    commands: List<ScriptCommandSpec>,
    onRun: (ScriptCommandSpec) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Dialog(onDismissRequest = onDismiss) {
        MoreCommandsList(commands, onRun, modifier, enabled)
    }
}

@Composable
private fun MoreCommandsList(
    commands: List<ScriptCommandSpec>,
    onRun: (ScriptCommandSpec) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.dialog
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    Column(
        modifier
            .widthIn(max = spacing.dialogWidth)
            .background(colors.surface, shape)
            .border(spacing.border, colors.border, shape)
            .padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(stringResource(R.string.panel_more_title), style = ThorSmTheme.type.title, color = colors.textPrimary)
        LazyColumn(
            Modifier.heightIn(max = spacing.pickerDialogMaxHeight),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            itemsIndexed(commands, key = { _, command -> command.id }) { index, command ->
                MoreCommandRow(
                    command = command,
                    onRun = { onRun(command) },
                    enabled = enabled,
                    modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun MoreCommandRow(command: ScriptCommandSpec, onRun: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.control
    val focused = focusState()
    val label = commandLabel(command).resolve()
    val tint = if (enabled) colors.textPrimary else colors.textTertiary
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.listRowHeight)
            .clip(shape)
            .background(if (focused.value) colors.accentSoft else colors.surface)
            .border(
                width = if (focused.value) spacing.focusRing else spacing.border,
                color = if (focused.value) colors.focusRing else colors.border,
                shape = shape,
            )
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                if (!enabled) disabled()
            }
            // Stays focusable while a command runs, so focus has a place to start and B still closes the list.
            .focusControl(focused) { if (enabled) onRun() }
            .onTap(enabled, onRun)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        commandIcon(command)?.let { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(spacing.xl)) }
        Text(
            label,
            style = ThorSmTheme.type.subtitle,
            color = tint,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@ThemePreviews
@Composable
private fun MoreCommandsPreview() {
    PreviewSurface {
        MoreCommandsList(AynRamScriptProfile.commands.drop(PREVIEW_SKIPPED), onRun = {})
    }
}

private const val PREVIEW_SKIPPED = 3
