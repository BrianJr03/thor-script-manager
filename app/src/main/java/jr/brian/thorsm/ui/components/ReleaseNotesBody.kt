package jr.brian.thorsm.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * A release's full notes inside a dialog body (one with `scrollBody = false`): they take the space the dialog has
 * left, scroll by touch and with the right stick, and the stick hint shows once they don't fit. Pass text that is
 * already readable (ReleaseNotesText.readable).
 */
@Composable
fun ColumnScope.ReleaseNotesBody(notes: String, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    ScrollingText(
        notes,
        modifier.weight(1f, fill = false).heightIn(max = ThorSmTheme.spacing.pickerDialogMaxHeight),
        scroll,
    )
    if (scroll.maxValue in 1 until Int.MAX_VALUE) {
        GamepadHints(listOf(GamepadHint(stringResource(R.string.glyph_right_stick), stringResource(R.string.hint_scroll))))
    }
}

@ThemePreviews
@Composable
private fun ReleaseNotesBodyPreview() {
    PreviewSurface {
        Column {
            ReleaseNotesBody(
                (1..20).joinToString("\n") { "- Line $it of the release notes, long enough to show how it wraps." },
            )
        }
    }
}
