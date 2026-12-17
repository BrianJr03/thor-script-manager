package jr.brian.thorsm.ui.tools.sync

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.top.SectionPane

/**
 * Needs a look, in place of Tools: [row]'s two saves side by side ([SyncConflictPane]), the kept one copied into the
 * other app. Focus starts on the first app's Keep this save; B (or Cancel) goes back to the card, except while the copy
 * runs. A pick that looks smaller ([shrinkPick]) shows the warning first; B closes just the warning.
 */
@Composable
fun SyncConflictHost(
    row: SyncGroupRow,
    busy: Boolean,
    picking: String?,
    onIntent: (SyncIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    shrinkPick: String? = null,
) {
    val first = remember { FocusRequester() }
    BackHandler { onIntent(SyncIntent.Back) }
    LaunchedEffect(row.id) {
        // The cards are laid out a frame after the pane, then Enter lands on the first Keep this save.
        withFrameNanos { }
        first.requestFocus(FocusDirection.Enter)
    }
    val names = row.members.associate { it.id to syncAppName(it) }
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SyncConflictPane(
            game = row.name,
            members = row.saves,
            appNames = names,
            onPick = { onIntent(SyncIntent.PickWinner(row.id, it)) },
            onCancel = { onIntent(SyncIntent.CloseConflict) },
            modifier = Modifier.focusRequester(first).focusGroup(),
            busy = busy,
            picking = picking,
            smallerApp = row.smallerApp.takeIf { row.knownReason == SyncReason.SHRINK },
            shrinkPick = shrinkPick,
            onConfirmShrink = { onIntent(SyncIntent.ConfirmShrink) },
        )
    }
}

@ThemePreviews
@Composable
private fun SyncConflictHostPreview() {
    PreviewSurface { SyncConflictHost(PreviewSync.rows[1].copy(saves = PreviewSync.conflictSaves), busy = false, picking = null, onIntent = {}, onLeaveLeft = {}) }
}

@ThemePreviews
@Composable
private fun SyncConflictHostShrinkPreview() {
    PreviewSurface {
        SyncConflictHost(PreviewSync.shrinkRow, busy = false, picking = null, onIntent = {}, onLeaveLeft = {}, shrinkPick = PreviewSync.asterwake.id)
    }
}
