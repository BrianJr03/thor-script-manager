package jr.brian.thorsm.ui.top

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.verticalFocusTrap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The left rail of the top screen. Moving onto an item opens its section right away, no A press needed. D-pad Right
 * goes into the content pane via [onRight].
 */
@Composable
fun Rail(
    current: TopSection,
    focusRequesters: Map<TopSection, FocusRequester>,
    onSelect: (TopSection) -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    Column(
        modifier
            .width(spacing.railWidth)
            .fillMaxHeight()
            .background(colors.rail)
            .verticalFocusTrap()
            .onKeyEvent { e ->
                if (e.key != Key.DirectionRight) return@onKeyEvent false
                if (e.type == KeyEventType.KeyDown) onRight()
                true
            }
            .padding(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        TopSection.entries.forEach { section ->
            RailItem(
                section = section,
                selected = section == current,
                onSelect = { onSelect(section) },
                modifier = focusRequesters[section]?.let { Modifier.focusRequester(it) } ?: Modifier,
            )
        }
    }
}

@Composable
private fun RailItem(section: TopSection, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    val shape = ThorSmTheme.shapes.control
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .clip(shape)
            .background(if (selected) colors.accentSoft else colors.rail)
            .border(
                width = if (focused.value) spacing.focusRing else spacing.border,
                color = if (focused.value) colors.focusRing else if (selected) colors.accent else colors.rail,
                shape = shape,
            )
            .onFocusChanged { if (it.isFocused) onSelect() }
            .focusControl(focused, onSelect)
            .onTap(onTap = onSelect)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        val tint = if (selected) colors.accent else colors.textSecondary
        Icon(section.icon, contentDescription = null, tint = tint, modifier = Modifier.size(spacing.xl))
        Text(stringResource(section.labelRes), style = ThorSmTheme.type.subtitle, color = if (selected) colors.textPrimary else colors.textSecondary)
    }
}

@ThemePreviews
@Composable
private fun RailPreview() {
    PreviewSurface {
        Rail(TopSection.VERSIONS, remember { emptyMap() }, {}, {})
    }
}
