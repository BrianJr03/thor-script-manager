package jr.brian.thorsm.ui.focus

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.takeOrElse
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The one focus look for every control, so the gamepad's focus reads the same everywhere. It clips to [shape], fills,
 * and draws the border; put it where a control used to set its own clip, background and border, before `focusControl`.
 *
 * - At rest: [fill] (default `surface`) with a 1dp [restingBorder] (default `border`).
 * - Focused: a 2dp `focusRing` with a `focusGap` band just inside it, on [focusedFill] (default `surfaceHigh`). The
 *   border stays inside the bounds, so nothing moves when focus arrives.
 * - [selected]: [selectedFill] (default `accent`), whether focused or not. Focus only adds the ring, and the gap keeps
 *   the ring clear of the accent, so selected and focused never look alike.
 * - [lift]: scales up by `motion.focusScale` when focused, for cards, buttons and fields only (never rows, the rail
 *   or chips). Reduced motion snaps and doesn't scale.
 *
 * [ring] replaces the ring color (a text field while typing). [restingBorderWidth] thickens the resting border (an
 * error). Only the look changes here: which control takes focus stays with `focusControl`.
 */
fun Modifier.thorFocus(
    focused: Boolean,
    shape: Shape,
    selected: Boolean = false,
    lift: Boolean = false,
    fill: Color = Color.Unspecified,
    focusedFill: Color = Color.Unspecified,
    selectedFill: Color = Color.Unspecified,
    restingBorder: Color = Color.Unspecified,
    restingBorderWidth: Dp = Dp.Unspecified,
    ring: Color = Color.Unspecified,
): Modifier = composed {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val target = when {
        selected -> selectedFill.takeOrElse { colors.accent }
        focused -> focusedFill.takeOrElse { colors.surfaceHigh }
        else -> fill.takeOrElse { colors.surface }
    }
    val background by animateColorAsState(target, motion.quick(), label = "focusFill")
    val liftScale by animateFloatAsState(if (focused && lift) motion.focusScale else 1f, motion.quick(), label = "focusScale")
    val outline = if (focused) {
        // The first border draws last, on top: the ring over the wider gap band.
        Modifier
            .border(spacing.focusRing, ring.takeOrElse { colors.focusRing }, shape)
            .border(spacing.focusRing + spacing.focusGap, colors.focusGap, shape)
    } else {
        Modifier.border(restingBorderWidth.takeOrElse { spacing.border }, restingBorder.takeOrElse { colors.border }, shape)
    }
    (if (lift) scale(liftScale) else this)
        .clip(shape)
        .background(background)
        .then(outline)
}

@Composable
private fun FocusSample(
    label: String,
    focused: Boolean,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    lift: Boolean = false,
    shape: Shape = ThorSmTheme.shapes.control,
) {
    val colors = ThorSmTheme.colors
    Box(
        modifier
            .heightIn(min = ThorSmTheme.spacing.touchTarget)
            .thorFocus(focused, shape, selected = selected, lift = lift)
            .padding(horizontal = ThorSmTheme.spacing.lg, vertical = ThorSmTheme.spacing.sm),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, style = ThorSmTheme.type.label, color = if (selected) colors.onAccent else colors.textPrimary)
    }
}

@Composable
private fun FocusSampleRow(title: String, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
        Text(
            title,
            style = ThorSmTheme.type.caption,
            color = ThorSmTheme.colors.textSecondary,
            modifier = Modifier.width(ThorSmTheme.spacing.appIcon + ThorSmTheme.spacing.xl),
        )
        content()
    }
}

@ThemePreviews
@Composable
private fun FocusStylePreview() {
    PreviewSurface {
        val shapes = ThorSmTheme.shapes
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            FocusSampleRow("Button") {
                FocusSample("Rest", focused = false, lift = true)
                FocusSample("Focused", focused = true, lift = true)
            }
            FocusSampleRow("Card") {
                FocusSample("Rest", focused = false, lift = true, shape = shapes.card)
                FocusSample("Focused", focused = true, lift = true, shape = shapes.card)
            }
            FocusSampleRow("Chip") {
                FocusSample("Rest", focused = false, shape = shapes.pill)
                FocusSample("Focused", focused = true, shape = shapes.pill)
                FocusSample("Selected", focused = false, selected = true, shape = shapes.pill)
                FocusSample("Both", focused = true, selected = true, shape = shapes.pill)
            }
            FocusSampleRow("Row") {
                FocusSample("Rest", focused = false)
                FocusSample("Focused", focused = true)
            }
        }
    }
}
