package jr.brian.thorsm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.ui.focus.LocalFocusedBounds
import jr.brian.thorsm.ui.focus.LocalInContentPane
import jr.brian.thorsm.ui.focus.RightStickWindowInput
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** A dialog button: label, kind and action. A button that isn't [enabled] shows dimmed and does nothing. */
data class DialogAction(
    val label: String,
    val onClick: () -> Unit,
    val kind: ButtonKind = ButtonKind.Secondary,
    val enabled: Boolean = true,
)

/**
 * A dialog that works with the gamepad: focus starts on [confirm] (on [dismiss] with [focusDismiss], or when confirm is
 * a [ButtonKind.Danger] and dismiss isn't, for a choice that shouldn't be one press away), the D-pad stays inside its
 * window, B / Back runs [onDismiss], and once it closes focus goes back to the control that opened it. [dismiss] is
 * optional (an information dialog has only one button). The body scrolls as a whole; with [scrollBody] off it doesn't,
 * so a child can take the space left with `weight` and scroll itself (long text in a [ScrollingText], which the right
 * stick scrolls too). [wide] uses the screen's width (up to the wide dialog token) instead of the system's narrow
 * dialog width, for long text.
 */
@Composable
fun ThorDialog(
    title: String,
    confirm: DialogAction,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismiss: DialogAction? = null,
    extra: DialogAction? = null,
    scrollBody: Boolean = true,
    wide: Boolean = false,
    focusDismiss: Boolean = false,
    body: @Composable ColumnScope.() -> Unit,
) {
    ReturnFocusOnClose()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = !wide)) {
        RightStickWindowInput()
        val margin = if (wide) Modifier.padding(horizontal = ThorSmTheme.spacing.xl) else Modifier
        // The dialog's buttons aren't the content pane's: they mustn't become the control the rail returns to.
        CompositionLocalProvider(LocalFocusedBounds provides null, LocalInContentPane provides false) {
            ThorDialogContent(
                title, confirm, margin.then(modifier), dismiss, extra, scrollBody, wide, focusDismiss, body,
            )
        }
    }
}

@Composable
private fun ThorDialogContent(
    title: String,
    confirm: DialogAction,
    modifier: Modifier = Modifier,
    dismiss: DialogAction? = null,
    extra: DialogAction? = null,
    scrollBody: Boolean = true,
    wide: Boolean = false,
    focusDismiss: Boolean = false,
    body: @Composable ColumnScope.() -> Unit,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val shape = ThorSmTheme.shapes.dialog
    val initialFocus = remember { FocusRequester() }
    val dismissTakesFocus = dismissTakesFocus(confirm.kind, dismiss?.kind, focusDismiss)
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val focused = requestUntilFocused(
            isFocused = { hasFocus },
            request = { initialFocus.requestFocusOrLog(TAG, logRefused = false) { "the dialog's first button" } },
            awaitFrame = { withFrameNanos { } },
        )
        if (!focused) AppLog.w(TAG) { "the dialog \"$title\" opened without focus" }
    }
    Column(
        modifier
            .onFocusChanged { hasFocus = it.hasFocus }
            .widthIn(max = if (wide) spacing.dialogWidthWide else spacing.dialogWidth)
            .background(colors.surface, shape)
            .border(spacing.border, colors.border, shape)
            .padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(title, style = ThorSmTheme.type.title, color = colors.textPrimary)
        // The body takes what the title and buttons leave and scrolls (or lets a child scroll), so the buttons always
        // stay on screen.
        val bodySpace = Modifier.weight(1f, fill = false)
        Column(
            if (scrollBody) bodySpace.verticalScroll(rememberScrollState()) else bodySpace,
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            content = body,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            dismiss?.let {
                ThorButton(it.label, it.onClick, kind = it.kind, enabled = it.enabled, focusRequester = initialFocus.takeIf { dismissTakesFocus })
            }
            extra?.let { ThorButton(it.label, it.onClick, kind = it.kind, enabled = it.enabled) }
            ThorButton(
                confirm.label,
                confirm.onClick,
                kind = confirm.kind,
                enabled = confirm.enabled,
                focusRequester = initialFocus.takeIf { !dismissTakesFocus },
            )
        }
    }
}

private const val TAG = "ThorDialog"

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

@ThemePreviews
@Composable
private fun ThorDialogLongTextPreview() {
    PreviewSurface {
        ThorDialogContent(
            title = "Install 8.7",
            confirm = DialogAction("Install", {}, ButtonKind.Primary),
            modifier = Modifier.heightIn(max = ThorSmTheme.spacing.pickerDialogMaxHeight),
            dismiss = DialogAction("Cancel", {}),
            scrollBody = false,
            wide = true,
        ) {
            ScrollingText(PREVIEW_NOTES, Modifier.weight(1f, fill = false))
        }
    }
}

private val PREVIEW_NOTES = List(5) {
    "The folder can now be anywhere on the internal storage, just not inside Android. If you have more than one copy, " +
        "the newest version runs."
}.joinToString("\n\n")
