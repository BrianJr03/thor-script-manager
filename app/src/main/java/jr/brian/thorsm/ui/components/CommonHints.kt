package jr.brian.thorsm.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R

/** True while the top screen is in full screen mode (Y): the rail is hidden. */
val LocalFullscreen = compositionLocalOf { false }

/** True while L2/R2 switch which script the top screen shows (there is more than one script). */
val LocalCanSwitchScripts = compositionLocalOf { false }

/** L2/R2 to the previous / next script, while [LocalCanSwitchScripts]; null otherwise. */
@Composable
fun scriptSwitchHint(): GamepadHint? = if (LocalCanSwitchScripts.current) {
    GamepadHint(stringResource(R.string.glyph_triggers), stringResource(R.string.hint_script))
} else {
    null
}

/**
 * A select, B back, L1/R1 section, L2/R2 script (unless the section passes its own L2/R2), a section's own hints, then
 * Y full screen (unless the section passes its own Y).
 */
@Composable
fun sectionHints(vararg extra: GamepadHint): List<GamepadHint> {
    val y = stringResource(R.string.glyph_y)
    val triggers = stringResource(R.string.glyph_triggers)
    val script = scriptSwitchHint()?.takeIf { extra.none { it.glyph == triggers } }
    val fullscreen = GamepadHint(
        y,
        stringResource(if (LocalFullscreen.current) R.string.hint_exit_fullscreen else R.string.hint_fullscreen),
    )
    return listOf(
        GamepadHint(stringResource(R.string.glyph_a), stringResource(R.string.hint_select)),
        GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_back)),
        GamepadHint(stringResource(R.string.glyph_shoulders), stringResource(R.string.hint_section)),
    ) + listOfNotNull(script) + extra + listOfNotNull(fullscreen.takeIf { extra.none { it.glyph == y } })
}
