package jr.brian.thorsm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/** One button hint: the glyph ("A", "L1") and what it does. */
data class GamepadHint(val glyph: String, val label: String)

/**
 * A row of button hints at the bottom of a screen. A hint that doesn't fit moves to a next line whole, so a label is
 * never broken in the middle ("Full scr een").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GamepadHints(hints: List<GamepadHint>, modifier: Modifier = Modifier) {
    val spacing = ThorSmTheme.spacing
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { HintChip(it) }
    }
}

@Composable
private fun HintChip(hint: GamepadHint) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .background(colors.surfaceHigh, ThorSmTheme.shapes.pill)
                .padding(horizontal = spacing.sm, vertical = spacing.xxs),
        ) {
            Text(hint.glyph, style = ThorSmTheme.type.label, color = colors.textPrimary)
        }
        Text(hint.label, style = ThorSmTheme.type.caption, color = colors.textSecondary, maxLines = 1, softWrap = false)
    }
}

@ThemePreviews
@Composable
private fun GamepadHintsPreview() {
    PreviewSurface {
        GamepadHints(listOf(GamepadHint("A", "Select"), GamepadHint("B", "Back"), GamepadHint("L1/R1", "Section"), GamepadHint("Y", "Start")))
    }
}
