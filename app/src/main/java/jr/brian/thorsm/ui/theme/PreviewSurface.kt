package jr.brian.thorsm.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Previews only: the app theme in the preview's night mode, on the background color. */
@Composable
fun PreviewSurface(content: @Composable () -> Unit) {
    ThorSmTheme(darkTheme = isSystemInDarkTheme()) {
        Box(Modifier.background(ThorSmTheme.colors.bg).padding(ThorSmTheme.spacing.lg)) { content() }
    }
}
