package jr.brian.thorsm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * First run: all-files access is needed to install into Download/AynRamScript. With root it can be granted directly;
 * otherwise the system setting opens.
 */
@Composable
fun StorageGate(rootAvailable: Boolean, onGrantWithRoot: () -> Unit, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusOrLog(TAG) { "the storage screen's first button" } }
    Box(
        modifier.fillMaxSize().background(colors.bg).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        ControlsCard(Modifier.widthIn(max = spacing.dialogWidth)) {
            Text(stringResource(R.string.storage_title), style = ThorSmTheme.type.title, color = colors.textPrimary)
            Text(stringResource(R.string.storage_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                if (rootAvailable) {
                    ThorButton(stringResource(R.string.storage_grant_root), onGrantWithRoot, kind = ButtonKind.Primary, focusRequester = first)
                    ThorButton(stringResource(R.string.storage_grant), onOpenSettings)
                } else {
                    ThorButton(stringResource(R.string.storage_grant), onOpenSettings, kind = ButtonKind.Primary, focusRequester = first)
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun StorageGatePreview() {
    PreviewSurface { StorageGate(rootAvailable = true, onGrantWithRoot = {}, onOpenSettings = {}) }
}

private const val TAG = "StorageGate"
