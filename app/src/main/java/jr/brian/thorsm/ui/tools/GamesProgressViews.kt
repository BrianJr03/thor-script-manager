package jr.brian.thorsm.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Over the last games list while it's made again: a moving bar and "Updating the list…". With reduced motion the bar
 * is left out and the note says it alone. Screen readers read the note once when it appears.
 */
@Composable
fun GamesUpdatingBar(modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .testTag(ToolsTags.GAMES_UPDATING)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs),
    ) {
        if (ThorSmTheme.motion.busyIndicator) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.surfaceHigh)
        }
        Text(stringResource(R.string.games_refreshing), style = ThorSmTheme.type.body, color = colors.accent)
    }
}

/**
 * In place of the games while there's no list to show yet: a spinner centered over [text] ("Reading the games…", or
 * another list's own note). With reduced motion the note shows alone; screen readers read it once when it appears.
 */
@Composable
fun GamesLoadingIndicator(modifier: Modifier = Modifier, text: String = stringResource(R.string.games_loading)) {
    val colors = ThorSmTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = ThorSmTheme.spacing.xxl)
            .testTag(ToolsTags.GAMES_LOADING)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md),
    ) {
        if (ThorSmTheme.motion.busyIndicator) CircularProgressIndicator(color = colors.accent, trackColor = colors.surfaceHigh)
        Text(
            text,
            style = ThorSmTheme.type.body,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@ThemePreviews
@Composable
private fun GamesUpdatingBarPreview() {
    PreviewSurface { GamesUpdatingBar() }
}

@ThemePreviews
@Composable
private fun GamesLoadingIndicatorPreview() {
    PreviewSurface { GamesLoadingIndicator() }
}
