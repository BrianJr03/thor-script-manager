package jr.brian.thorsm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.window.Dialog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** A dialog button: label, kind and action. */
data class DialogAction(val label: String, val onClick: () -> Unit, val kind: ButtonKind = ButtonKind.Secondary)

/**
 * A dialog that works with the gamepad: focus starts on [confirm], B / Back runs [onDismiss]. [dismiss] is optional
 * (an information dialog has only one button).
 */
@Composable
fun ThorDialog(
    title: String,
    confirm: DialogAction,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismiss: DialogAction? = null,
    extra: DialogAction? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        ThorDialogContent(title, confirm, modifier, dismiss, extra, body)
    }
}

@Composable
private fun ThorDialogContent(
    title: String,
    confirm: DialogAction,
    modifier: Modifier = Modifier,
    dismiss: DialogAction? = null,
    extra: DialogAction? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.dialog
    val confirmFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { confirmFocus.requestFocus() } }
    Column(
        modifier
            .widthIn(max = spacing.dialogWidth)
            .background(colors.surface, shape)
            .border(spacing.border, colors.border, shape)
            .padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(title, style = ThorSmTheme.type.title, color = colors.textPrimary)
        // The body scrolls so the buttons always stay on screen, even with long release notes.
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            content = body,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            dismiss?.let { ThorButton(it.label, it.onClick, kind = it.kind) }
            extra?.let { ThorButton(it.label, it.onClick, kind = it.kind) }
            ThorButton(confirm.label, confirm.onClick, kind = confirm.kind, focusRequester = confirmFocus)
        }
    }
}

@Composable
fun DialogText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
}

@ThemePreviews
@Composable
private fun ThorDialogPreview() {
    PreviewSurface {
        ThorDialogContent(
            title = "Replace the running version?",
            confirm = DialogAction("Start 8.4-auto", {}, ButtonKind.Primary),
            dismiss = DialogAction("Cancel", {}),
        ) {
            DialogText("8.3-16gb is running. Starting 8.4-auto stops it first. Only one copy runs at a time.")
        }
    }
}
