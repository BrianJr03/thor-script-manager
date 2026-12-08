package jr.brian.thorsm.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R

/** A select, B back, L1/R1 section, plus a section's own hints. */
@Composable
fun sectionHints(vararg extra: GamepadHint): List<GamepadHint> = listOf(
    GamepadHint(stringResource(R.string.glyph_a), stringResource(R.string.hint_select)),
    GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_back)),
    GamepadHint(stringResource(R.string.glyph_shoulders), stringResource(R.string.hint_section)),
) + extra
