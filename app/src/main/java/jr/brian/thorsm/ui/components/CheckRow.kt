package jr.brian.thorsm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * One row of a checklist: its tick, [label], and [detail] at the end (a size, a count). A or a tap ticks or unticks it
 * ([onToggle]); a touch target tall, so it works in a dialog with the D-pad and by touch.
 */
@Composable
fun CheckRow(label: String, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, detail: String? = null) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    val state = stringResource(if (checked) R.string.games_ticked else R.string.games_unticked)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .thorFocus(focused.value, ThorSmTheme.shapes.control, restingBorder = if (checked) colors.ram else colors.border)
            .focusControl(focused, onToggle)
            .semantics { stateDescription = state }
            .onTap(onTap = onToggle)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        // Decorative: the row's state description says whether it's ticked.
        Icon(
            imageVector = if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
            contentDescription = null,
            tint = if (checked) colors.ram else colors.textSecondary,
        )
        Text(
            label,
            style = ThorSmTheme.type.subtitle,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        detail?.let { Text(it, style = ThorSmTheme.type.label, color = colors.textSecondary) }
    }
}

@ThemePreviews
@Composable
private fun CheckRowPreview() {
    PreviewSurface {
        CheckRow("8.5-16gb", checked = true, onToggle = {}, detail = "96 KB")
    }
}

@ThemePreviews
@Composable
private fun CheckRowUntickedPreview() {
    PreviewSurface {
        CheckRow("8.4-auto", checked = false, onToggle = {}, detail = "88 KB")
    }
}
