package jr.brian.thorsm.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R

/** True while the top screen is in full screen mode (Y): the rail is hidden. */
val LocalFullscreen = compositionLocalOf { false }

/**
 * A select, B back, L1/R1 section, Y full screen, plus a section's own hints. A section that gives Y its own meaning
 * (Versions: start plus on the focused version) passes a Y hint, which replaces the full screen one.
 */
@Composable
fun sectionHints(vararg extra: GamepadHint): List<GamepadHint> {
    val y = stringResource(R.string.glyph_y)
    val fullscreen = GamepadHint(
        y,
        stringResource(if (LocalFullscreen.current) R.string.hint_exit_fullscreen else R.string.hint_fullscreen),
    )
    return listOf(
        GamepadHint(stringResource(R.string.glyph_a), stringResource(R.string.hint_select)),
        GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_back)),
        GamepadHint(stringResource(R.string.glyph_shoulders), stringResource(R.string.hint_section)),
    ) + extra + listOfNotNull(fullscreen.takeIf { extra.none { it.glyph == y } })
}
