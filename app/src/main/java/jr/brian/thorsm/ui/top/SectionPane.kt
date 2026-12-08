package jr.brian.thorsm.ui.top

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.focus.PaddedBringIntoView
import jr.brian.thorsm.ui.focus.paneDpadNavigation
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The scrolling content pane of a top-screen section: D-pad up/down move through the controls (scrolling to the very
 * top/bottom past the last one), Left goes back to the rail via [onLeaveLeft]. [hints] sit under the content.
 */
@Composable
fun SectionPane(
    onLeaveLeft: () -> Unit,
    hints: List<GamepadHint>,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = ThorSmTheme.spacing
    Column(modifier.fillMaxSize()) {
        PaddedBringIntoView {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .paneDpadNavigation(scroll, onLeaveLeft)
                    .verticalScroll(scroll)
                    .padding(spacing.xl),
                verticalArrangement = Arrangement.spacedBy(spacing.lg),
                content = content,
            )
        }
        GamepadHints(hints, Modifier.padding(horizontal = spacing.xl, vertical = spacing.md))
    }
}
