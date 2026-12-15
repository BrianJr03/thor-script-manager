package jr.brian.thorsm.ui.top

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import jr.brian.thorsm.ui.focus.PaddedBringIntoView
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.focus.verticalFocusTrap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The left rail of the top screen: [sections] (the ones the selected script supports), with the script [switcher] above
 * them when there is more than one script. D-pad Up/Down on the rail only moves focus; nothing opens on the way. A on an
 * item opens its section and goes into its content ([onOpen]); a tap opens it ([onSelect]). Focus that lands on an
 * item by itself (Android gives the first item focus when the focused control disappears) never switches either. The
 * switcher isn't a section: Up from the first section focuses it, and Down from it goes back to the first section.
 * D-pad Right goes into the shown section's content via [onRight]. The switcher stays put while the sections scroll under it, so
 * every section can be reached on a short screen or at a large font size; a focused section scrolls into view.
 */
@Composable
fun Rail(
    current: TopSection,
    sections: List<TopSection>,
    focusRequesters: Map<TopSection, FocusRequester>,
    onSelect: (TopSection) -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
    onOpen: (TopSection) -> Unit = onSelect,
    switcher: (@Composable (Modifier) -> Unit)? = null,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    var focusedIndex by remember { mutableIntStateOf(-1) }
    var switcherFocused by remember { mutableStateOf(false) }
    val switcherFocus = remember { FocusRequester() }
    Column(
        modifier
            .width(spacing.railWidth)
            .fillMaxHeight()
            .background(colors.rail)
            .verticalFocusTrap()
            .onKeyEvent { e ->
                val step = when (e.key) {
                    Key.DirectionRight -> {
                        if (e.type == KeyEventType.KeyDown) onRight()
                        return@onKeyEvent true
                    }
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    else -> return@onKeyEvent false
                }
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent true
                if (switcher != null && focusedIndex == 0 && step < 0) {
                    switcherFocus.requestFocusOrLog(TAG) { "the script switcher" }
                    return@onKeyEvent true
                }
                val from = if (switcherFocused) -1 else focusedIndex
                val target = sections.getOrNull(from + step)
                if ((switcherFocused || focusedIndex >= 0) && target != null) {
                    focusRequesters[target]?.requestFocusOrLog(TAG) { "the rail's $target item" }
                }
                true
            }
            .padding(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        switcher?.invoke(
            Modifier
                .padding(bottom = spacing.sm)
                .focusRequester(switcherFocus)
                .onFocusChanged { switcherFocused = it.isFocused },
        )
        PaddedBringIntoView {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                sections.forEachIndexed { index, section ->
                    RailItem(
                        section = section,
                        selected = section == current,
                        onSelect = { onSelect(section) },
                        onOpen = { onOpen(section) },
                        modifier = (focusRequesters[section]?.let { Modifier.focusRequester(it) } ?: Modifier)
                            .testTag(RailTags.item(section))
                            .onFocusChanged { if (it.isFocused) focusedIndex = index else if (focusedIndex == index) focusedIndex = -1 },
                    )
                }
            }
        }
    }
}

@Composable
private fun RailItem(
    section: TopSection,
    selected: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    val shape = ThorSmTheme.shapes.control
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .thorFocus(
                focused.value,
                shape,
                selected = selected,
                fill = colors.rail,
                selectedFill = colors.accentSoft,
                restingBorder = if (selected) colors.accent else colors.rail,
            )
            .focusControl(focused, onOpen)
            .onTap(onTap = onSelect)
            // The 48dp minimum height keeps the touch target; the tight padding only matters at large font sizes.
            .padding(horizontal = spacing.md, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        val tint = if (selected) colors.accent else colors.textSecondary
        Icon(section.icon, contentDescription = null, tint = tint, modifier = Modifier.size(spacing.xl))
        RailLabel(stringResource(section.labelRes), if (selected) colors.textPrimary else colors.textSecondary)
    }
}

/** One line in the fixed-width rail: shrinks toward caption size at large font instead of breaking mid-word. */
@Composable
private fun RailLabel(text: String, color: Color, modifier: Modifier = Modifier) {
    val type = ThorSmTheme.type
    Text(
        text,
        modifier = modifier,
        style = type.subtitle,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = type.caption.fontSize, maxFontSize = type.subtitle.fontSize),
    )
}

@ThemePreviews
@Composable
private fun RailPreview() {
    PreviewSurface {
        Rail(TopSection.BROWSE, TopSection.entries, remember { emptyMap() }, {}, {})
    }
}

@ThemePreviews
@Composable
private fun RailWithSwitcherPreview() {
    PreviewSurface {
        Rail(
            current = TopSection.ACTIVE,
            sections = listOf(TopSection.ACTIVE, TopSection.BROWSE, TopSection.CODE, TopSection.SETTINGS),
            focusRequesters = remember { emptyMap() },
            onSelect = {},
            onRight = {},
            switcher = { ScriptSwitcherPill(ScriptOption("otherscript", "OtherScript", running = false), onOpen = {}, modifier = it) },
        )
    }
}

@Preview(name = "Light, large font", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 640, heightDp = 640, fontScale = 2f)
@Preview(name = "Dark, large font", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 640, heightDp = 640, fontScale = 2f)
@Composable
private fun RailLargeFontPreview() {
    PreviewSurface {
        Rail(TopSection.PERFORMANCE, TopSection.entries, remember { emptyMap() }, {}, {})
    }
}

/** Every section under the switcher on a short screen: the list scrolls, the switcher stays. */
@ThemePreviews
@Composable
private fun RailShortScreenPreview() {
    PreviewSurface {
        Rail(
            current = TopSection.UNINSTALL,
            sections = TopSection.entries,
            focusRequesters = remember { emptyMap() },
            onSelect = {},
            onRight = {},
            modifier = Modifier.height(ThorSmTheme.spacing.pickerDialogMaxHeight),
            switcher = { ScriptSwitcherPill(ScriptOption("aynramscript", "AynRamScript", running = true), onOpen = {}, modifier = it) },
        )
    }
}

private const val TAG = "Rail"
