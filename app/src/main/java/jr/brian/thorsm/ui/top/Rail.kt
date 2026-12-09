package jr.brian.thorsm.ui.top

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import jr.brian.thorsm.BuildConfig
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.focus.PaddedBringIntoView
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.verticalFocusTrap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The left rail of the top screen: [sections] (the ones the selected script supports), with the script [switcher] above
 * them when there is more than one script. D-pad Up/Down on the rail moves to the next section and opens it right
 * away, no A press needed. Only those key presses open sections: focus that lands on an item by itself (Android gives
 * the first item focus when the focused control disappears) must not switch away. The switcher isn't a section: Up
 * from the first section focuses it without opening anything, and Down from it goes back to the first section.
 * D-pad Right goes into the content pane via [onRight]. The switcher stays put while the sections scroll under it, so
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
                    runCatching { switcherFocus.requestFocus() }
                    return@onKeyEvent true
                }
                val from = if (switcherFocused) -1 else focusedIndex
                val target = sections.getOrNull(from + step)
                if ((switcherFocused || focusedIndex >= 0) && target != null) {
                    runCatching { focusRequesters[target]?.requestFocus() }
                    onSelect(target)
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
                        modifier = (focusRequesters[section]?.let { Modifier.focusRequester(it) } ?: Modifier)
                            .onFocusChanged { if (it.isFocused) focusedIndex = index else if (focusedIndex == index) focusedIndex = -1 },
                    )
                }
                if (BuildConfig.DEBUG) DebugBuildPill(Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

/** Marks a debug build, so it can't be mistaken for the installed release next to it. */
@Composable
private fun DebugBuildPill(modifier: Modifier = Modifier) {
    StatusPill(stringResource(R.string.rail_debug_build), ThorSmTheme.colors.warning, modifier.padding(top = ThorSmTheme.spacing.sm))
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
            .focusControl(focused, onSelect)
            .onTap(onTap = onSelect)
            // The 48dp minimum height keeps the touch target; the tight padding only matters at large font sizes.
            .padding(horizontal = spacing.md, vertical = spacing.xs),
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
