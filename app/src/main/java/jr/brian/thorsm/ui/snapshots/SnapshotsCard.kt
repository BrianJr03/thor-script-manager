package jr.brian.thorsm.ui.snapshots

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Opens the snapshot browser, with how many snapshots the last list had and when the newest was taken. Shown in
 * Active and in Tools for a script that keeps snapshots, under the Watched emulators card.
 */
@Composable
fun SnapshotsCard(
    state: SnapshotsUiState,
    scriptName: String,
    enabled: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    openButton: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.snapshots_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.snapshots_card_body, scriptName), style = ThorSmTheme.type.body, color = colors.textSecondary)
        Text(snapshotsSummary(state), style = ThorSmTheme.type.body, color = colors.textSecondary)
        ThorButton(
            stringResource(R.string.snapshots_open), onOpen, Modifier.testTag(SnapshotsTags.OPEN),
            kind = ButtonKind.Primary, enabled = enabled, focusRequester = openButton,
        )
    }
}

/** "12 snapshots of 3 emulators, newest Dec 9, 2026, 10:40 PM", no snapshots yet, or not listed yet. */
@Composable
private fun snapshotsSummary(state: SnapshotsUiState): String {
    val newest = state.newest
    return when {
        !state.listed -> stringResource(R.string.snapshots_card_no_list)
        newest == null -> stringResource(R.string.snapshots_card_none)
        else -> stringResource(
            R.string.snapshots_card_summary,
            pluralStringResource(R.plurals.snapshots_count, state.total, state.total),
            pluralStringResource(R.plurals.snapshots_emulator_count, state.emulators.size, state.emulators.size),
            takenAt(newest),
        )
    }
}

@ThemePreviews
@Composable
private fun SnapshotsCardPreview() {
    PreviewSurface {
        SnapshotsCard(SnapshotsUiState(available = true, listed = true, emulators = PreviewSnapshots.emulators), "SaveScript", enabled = true, onOpen = {})
    }
}

@ThemePreviews
@Composable
private fun SnapshotsCardNotListedPreview() {
    PreviewSurface { SnapshotsCard(SnapshotsUiState(available = true), "SaveScript", enabled = true, onOpen = {}) }
}
