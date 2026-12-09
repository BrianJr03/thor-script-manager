package jr.brian.thorsm.ui.components

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** What a [ThorTextField] holds: plain text, or a file path (monospace, no autocorrect or capitals). */
enum class TextFieldKind { SingleLine, Path }

/**
 * The app's text field, safe to use with the gamepad. The D-pad stops on it like a button (focus ring, no keyboard),
 * so Up / Down move past it. A (or a tap) opens the keyboard; B, Done or closing the keyboard ends editing and leaves
 * focus on the field, never leaving the screen. While editing, Up / Down end editing and move focus that way.
 *
 * Stateless: [value] comes in, edits go out through [onValueChange]. [errorMessage] shows the error state. Without
 * [showLabel] (a compact search beside other controls) the label isn't drawn but TalkBack still reads it.
 */
@Composable
fun ThorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    kind: TextFieldKind = TextFieldKind.SingleLine,
    placeholder: String? = null,
    errorMessage: String? = null,
    enabled: Boolean = true,
    onDone: () -> Unit = {},
    showLabel: Boolean = true,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val type = ThorSmTheme.type
    val motion = ThorSmTheme.motion
    val focused = focusState()
    var editing by remember { mutableStateOf(false) }
    val outer = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val isError = errorMessage != null
    val active = enabled && (focused.value || editing)

    fun stopEditing() {
        if (!editing) return
        editing = false
        keyboard?.hide()
        runCatching { outer.requestFocus() }
    }

    LaunchedEffect(editing) {
        if (editing) {
            runCatching { field.requestFocus() }
            keyboard?.show()
        }
    }
    ImeClosedEffect(editing) { stopEditing() }

    val fill by animateColorAsState(
        targetValue = if (active) colors.accentSoft else colors.surfaceHigh,
        animationSpec = motion.quick(),
        label = "textFieldFill",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            editing -> colors.accent
            active -> colors.focusRing
            isError -> colors.danger
            else -> colors.border
        },
        animationSpec = motion.quick(),
        label = "textFieldBorder",
    )
    val scale by animateFloatAsState(if (focused.value && enabled) motion.focusScale else 1f, motion.quick(), label = "textFieldScale")
    val textStyle = when (kind) {
        TextFieldKind.SingleLine -> type.body
        TextFieldKind.Path -> type.mono
    }.copy(color = if (enabled) colors.textPrimary else colors.textTertiary)
    val shape = ThorSmTheme.shapes.control

    Column(
        modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        if (showLabel) Text(label, style = type.label, color = if (isError) colors.danger else colors.textSecondary)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .scale(scale)
                .heightIn(min = spacing.touchTarget)
                .clip(shape)
                .background(fill)
                .border(
                    width = if (active || isError) spacing.focusRing else spacing.border,
                    color = borderColor,
                    shape = shape,
                )
                .focusRequester(outer)
                .focusProperties { canFocus = enabled }
                .focusControl(focused) { if (enabled) editing = true }
                .onTap(enabled) { editing = true }
                .tapToEdit(enabled && !editing) { editing = true }
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = kind.keyboardOptions(),
                keyboardActions = KeyboardActions(onDone = { stopEditing(); onDone() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        if (errorMessage != null) error(errorMessage)
                        if (!showLabel) contentDescription = label
                    }
                    .focusRequester(field)
                    .focusProperties { canFocus = editing }
                    .onFocusChanged { if (editing && !it.hasFocus) editing = false }
                    .onPreviewKeyEvent { e ->
                        when {
                            !editing -> false
                            e.key == Key.ButtonB -> {
                                if (e.type == KeyEventType.KeyDown) stopEditing()
                                true
                            }
                            e.key == Key.DirectionUp || e.key == Key.DirectionDown -> {
                                if (e.type == KeyEventType.KeyDown) {
                                    stopEditing()
                                    focusManager.moveFocus(if (e.key == Key.DirectionUp) FocusDirection.Up else FocusDirection.Down)
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    // Left / Right at either end of the text stay in the field instead of sending focus to the rail.
                    .onKeyEvent { e -> editing && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight) },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, style = textStyle.copy(color = colors.textTertiary), maxLines = 1)
                        }
                        inner()
                    }
                },
            )
        }
        if (errorMessage != null) {
            Text(errorMessage, style = type.caption, color = colors.danger)
        }
    }
}

/**
 * A tap anywhere on the field starts editing while [active] (not editing yet). It's taken before the text inside sees
 * it: that text can't take focus until editing starts, yet it would still use up the tap, so a tap on the text did
 * nothing. While editing, taps go to the text as usual (placing the cursor).
 */
private fun Modifier.tapToEdit(active: Boolean, onTap: () -> Unit): Modifier = pointerInput(active) {
    if (!active) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(pass = PointerEventPass.Initial)
        down.consume()
        val up = waitForUpOrCancellation(pass = PointerEventPass.Initial) ?: return@awaitEachGesture
        up.consume()
        onTap()
    }
}

/** Ends editing when the keyboard closes another way (the system Back key while the keyboard is up). */
@Composable
private fun ImeClosedEffect(editing: Boolean, onClosed: () -> Unit) {
    val imeShown = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var wasShown by remember { mutableStateOf(false) }
    LaunchedEffect(editing, imeShown) {
        if (!editing) {
            wasShown = false
        } else if (imeShown) {
            wasShown = true
        } else if (wasShown) {
            wasShown = false
            onClosed()
        }
    }
}

private fun TextFieldKind.keyboardOptions(): KeyboardOptions = when (this) {
    TextFieldKind.SingleLine -> KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)
    TextFieldKind.Path -> KeyboardOptions(
        capitalization = KeyboardCapitalization.None,
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Uri,
        imeAction = ImeAction.Done,
    )
}

private const val DISABLED_ALPHA = 0.5f

@ThemePreviews
@Composable
private fun ThorTextFieldPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            ThorTextField(value = "", onValueChange = {}, label = "Name", placeholder = "My script")
            ThorTextField(value = "Download/AynRamScript", onValueChange = {}, label = "Folder", kind = TextFieldKind.Path)
            ThorTextField(
                value = "Download/Nowhere",
                onValueChange = {},
                label = "Folder",
                kind = TextFieldKind.Path,
                errorMessage = "That folder doesn't exist.",
            )
            ThorTextField(value = "Locked", onValueChange = {}, label = "Disabled", enabled = false)
        }
    }
}

@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, fontScale = 2f)
@Composable
private fun ThorTextFieldLargeFontPreview() {
    PreviewSurface {
        ThorTextField(value = "8.4-auto", onValueChange = {}, label = "Version", modifier = Modifier.fillMaxWidth())
    }
}
