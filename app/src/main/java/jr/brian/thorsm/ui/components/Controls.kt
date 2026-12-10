package jr.brian.thorsm.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import jr.brian.thorsm.BuildConfig
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

enum class ButtonKind { Primary, Secondary, Danger, Ram }

/**
 * The app's button. Focusable for the gamepad (A / center / Enter activates) with a clear focus ring and fill, and
 * clickable by touch. [big] is the control panel size. [stacked] puts the icon above the label in the smaller button
 * type, for a row of narrow big buttons.
 */
@Composable
fun ThorButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Secondary,
    enabled: Boolean = true,
    big: Boolean = false,
    icon: ImageVector? = null,
    focusRequester: FocusRequester? = null,
    stacked: Boolean = false,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val focused = focusState()
    val isFocused = focused.value && enabled
    val base = when (kind) {
        ButtonKind.Primary -> colors.accent
        ButtonKind.Danger -> colors.danger
        ButtonKind.Ram -> colors.ram
        ButtonKind.Secondary -> colors.surfaceHigh
    }
    val content = if (kind == ButtonKind.Secondary) colors.textPrimary else colors.onAccent
    val fill by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceHigh.copy(alpha = DISABLED_ALPHA)
            isFocused && kind == ButtonKind.Secondary -> colors.accentSoft
            isFocused && kind == ButtonKind.Primary -> colors.accentFocused
            else -> base
        },
        animationSpec = motion.quick(),
        label = "buttonFill",
    )
    val scale by animateFloatAsState(if (isFocused) motion.focusScale else 1f, motion.quick(), label = "buttonScale")
    val shape = ThorSmTheme.shapes.control
    val tint = if (enabled) content else colors.textTertiary
    val surface = modifier
        .scale(scale)
        .defaultMinSize(minHeight = if (big) spacing.bigButton else spacing.touchTarget)
        .clip(shape)
        .background(fill)
        .border(
            // The ring stays on a focused button that turned disabled, so the D-pad user still sees where they are.
            width = if (focused.value) spacing.focusRing else spacing.border,
            color = if (focused.value) colors.focusRing else colors.border,
            shape = shape,
        )
        .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
        // A disabled button is skipped by the D-pad, but one that disables itself while focused (Check for updates,
        // panel commands while busy) keeps the focus: dropping it would leave nothing focused and B dead.
        .focusProperties { canFocus = enabled || focused.value }
        .then(if (enabled) Modifier else Modifier.disabledButtonSemantics())
        .focusControl(focused) { if (enabled) onClick() }
        .onTap(enabled, onClick)
    if (stacked) {
        Column(
            surface.padding(horizontal = spacing.sm, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(spacing.xl))
            ButtonLabel(text, ThorSmTheme.type.button, tint)
        }
    } else {
        Row(
            surface.padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.CenterHorizontally),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(spacing.xl))
            ButtonLabel(text, if (big) ThorSmTheme.type.bigButton else ThorSmTheme.type.button, tint)
        }
    }
}

private fun Modifier.disabledButtonSemantics(): Modifier = semantics(mergeDescendants = true) {
    role = Role.Button
    disabled()
}

@Composable
private fun ButtonLabel(text: String, style: TextStyle, color: Color) {
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 2,
        textAlign = TextAlign.Center,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * A focusable card for list items. Shows a focus ring and lifts when focused; [onActivate] runs on A or a tap.
 * Extra gamepad keys (X / Y) go in [modifier] via `gamepadActions`.
 */
@Composable
fun FocusCard(
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.(focused: Boolean) -> Unit,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val focused = focusState()
    val scale by animateFloatAsState(if (focused.value) motion.focusScale else 1f, motion.quick(), label = "cardScale")
    val shape = ThorSmTheme.shapes.card
    Column(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(if (focused.value) colors.surfaceHigh else colors.surface)
            .border(
                width = if (focused.value) spacing.focusRing else spacing.border,
                color = when {
                    focused.value -> colors.focusRing
                    highlighted -> colors.ram
                    else -> colors.border
                },
                shape = shape,
            )
            .focusControl(focused, onActivate)
            .onTap(onTap = onActivate)
            .padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        content(focused.value)
    }
}

/**
 * A card with no controls inside (information, charts, notes). By default it takes gamepad focus itself, with the
 * same focus ring and lift as [FocusCard], so the D-pad can stop on it and scroll it into view (charts between
 * controls). A does nothing. With [focusable] false the D-pad passes it by: for a card at the end of a pane, which
 * the pane's scroll to the very bottom shows anyway.
 */
@Composable
fun InfoCard(modifier: Modifier = Modifier, focusable: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val focused = focusState()
    val scale by animateFloatAsState(if (focused.value) motion.focusScale else 1f, motion.quick(), label = "infoCardScale")
    val shape = ThorSmTheme.shapes.card
    Column(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(if (focused.value) colors.surfaceHigh else colors.surface)
            .border(
                width = if (focused.value) spacing.focusRing else spacing.border,
                color = if (focused.value) colors.focusRing else colors.border,
                shape = shape,
            )
            .then(if (focusable) Modifier.focusControl(focused) {} else Modifier)
            .padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        content = content,
    )
}

/**
 * A card that holds controls (buttons, chips). The card itself never takes focus; the D-pad goes straight to the
 * controls inside, which show their own focus. Coming down into it lands on the first control, not on whichever one
 * happens to sit nearest; coming up from below keeps the nearest one (the bottom row).
 */
@Composable
fun ControlsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = ThorSmTheme.shapes.card
    val group = remember { FocusRequester() }
    Column(
        modifier = modifier
            .focusRequester(group)
            .focusProperties {
                onEnter = {
                    // Redirects the move in place to the first control. Cancelling it and asking again later made the
                    // move report "nothing further down", so the pane scrolled to its bottom (#83). If the redirect is
                    // refused, the move lands on the nearest control as usual.
                    if (requestedFocusDirection == FocusDirection.Down) group.requestFocus(FocusDirection.Enter)
                }
            }
            .focusGroup()
            .clip(shape)
            .background(ThorSmTheme.colors.surface)
            .border(ThorSmTheme.spacing.border, ThorSmTheme.colors.border, shape)
            .padding(ThorSmTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
        content = content,
    )
}

/** A selectable chip (package picker, session picker, settings choices). */
@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    val shape = ThorSmTheme.shapes.pill
    Box(
        modifier = modifier
            .heightIn(min = spacing.touchTarget)
            .clip(shape)
            .background(if (selected) colors.accent else colors.surfaceHigh)
            .border(
                width = if (focused.value) spacing.focusRing else spacing.border,
                color = if (focused.value) colors.focusRing else colors.border,
                shape = shape,
            )
            .focusControl(focused, onClick)
            .onTap(onTap = onClick)
            .padding(horizontal = spacing.lg, vertical = spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = ThorSmTheme.type.label, color = if (selected) colors.onAccent else colors.textPrimary)
    }
}

/**
 * A section's title, and its [subtitle]. In a debug build the title ends in " · DEBUG", so the build can't be mistaken
 * for the installed release next to it. [compact] (a picker that needs the room for its list) sets the title smaller,
 * on one line.
 */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null, compact: Boolean = false) {
    SectionHeaderContent(title, subtitle, debugMarker = BuildConfig.DEBUG, modifier, compact)
}

@Composable
private fun SectionHeaderContent(
    title: String,
    subtitle: String?,
    debugMarker: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val style = if (compact) ThorSmTheme.type.title else ThorSmTheme.type.display
    val lines = if (compact) 1 else Int.MAX_VALUE
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        if (debugMarker) {
            val description = stringResource(R.string.debug_marker_description, title)
            Text(
                debugTitle(title),
                style = style,
                color = ThorSmTheme.colors.textPrimary,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { contentDescription = description },
            )
        } else {
            Text(title, style = style, color = ThorSmTheme.colors.textPrimary, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
        if (subtitle != null) Text(subtitle, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
    }
}

/** "[title] · DEBUG": the separator in the title's color, DEBUG in the warning color. */
@Composable
private fun debugTitle(title: String): AnnotatedString {
    val separator = stringResource(R.string.debug_marker_separator)
    val marker = stringResource(R.string.debug_marker)
    val warning = ThorSmTheme.colors.warning
    return buildAnnotatedString {
        append(title)
        append(separator)
        withStyle(SpanStyle(color = warning)) { append(marker) }
    }
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    val spacing = ThorSmTheme.spacing
    Box(
        modifier
            .clip(ThorSmTheme.shapes.pill)
            .background(color.copy(alpha = PILL_ALPHA))
            .border(spacing.border, color, ThorSmTheme.shapes.pill)
            .padding(horizontal = spacing.md, vertical = spacing.xs),
    ) {
        Text(text, style = ThorSmTheme.type.label, color = color)
    }
}

/** A label/value line in an info card. [valueLeading] (a status dot, say) sits in front of the value. */
@Composable
fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = ThorSmTheme.colors.textPrimary,
    valueStyle: TextStyle = ThorSmTheme.type.body,
    valueLeading: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        Text(label, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary, modifier = Modifier.weight(LABEL_WEIGHT))
        Row(
            Modifier.weight(VALUE_WEIGHT),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
        ) {
            valueLeading?.invoke()
            Text(value, style = valueStyle, color = valueColor)
        }
    }
}

private const val DISABLED_ALPHA = 0.5f
private const val PILL_ALPHA = 0.15f
private const val LABEL_WEIGHT = 0.4f
private const val VALUE_WEIGHT = 0.6f

@ThemePreviews
@Composable
private fun ControlsPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            SectionHeader("Versions", subtitle = "Installed in Download/AynRamScript")
            Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
                ThorButton("Start plus", {}, kind = ButtonKind.Ram, icon = Icons.Filled.PlayArrow)
                ThorButton("Stop", {}, kind = ButtonKind.Danger)
                ThorButton("Report", {})
                ThorButton("Disabled", {}, enabled = false)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
                ChoiceChip("Auto", selected = true, onClick = {})
                ChoiceChip("16 GB", selected = false, onClick = {})
                StatusPill("Running", ThorSmTheme.colors.ram)
            }
            InfoCard { InfoRow("Mode", "plus") }
            ControlsCard { ThorButton("Stop", {}, kind = ButtonKind.Danger) }
            FocusCard(onActivate = {}, highlighted = true) { Text("8.3-16gb", color = ThorSmTheme.colors.textPrimary) }
        }
    }
}

@ThemePreviews
@Composable
private fun SectionHeaderPreview() {
    PreviewSurface {
        SectionHeaderContent(stringResource(R.string.browse_title), stringResource(R.string.browse_subtitle), debugMarker = false)
    }
}

@ThemePreviews
@Composable
private fun SectionHeaderDebugPreview() {
    PreviewSurface {
        SectionHeaderContent(stringResource(R.string.browse_title), stringResource(R.string.browse_subtitle), debugMarker = true)
    }
}
