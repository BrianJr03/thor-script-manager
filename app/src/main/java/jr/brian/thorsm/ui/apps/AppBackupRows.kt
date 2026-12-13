package jr.brian.thorsm.ui.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppBlock
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.snapshots.localTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.AppIcon
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * One app in the picker: its icon, its name (or its package in monospace), and its size (APK and data). An app that
 * can't be backed up is dimmed with the reason under its name, and A does nothing on it. With [twoLines] (no bottom
 * screen for the details) the package and the last backup go on a second line. A or a tap asks to back it up
 * ([onBackUp]); Left goes back to the rail.
 */
@Composable
fun AppBackupRow(
    row: AppRow,
    twoLines: Boolean,
    onBackUp: () -> Unit,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    val block = row.app.block
    val state = block?.let { blockText(it) } ?: stringResource(R.string.app_backups_row_can_back_up)
    val activate = if (block == null) onBackUp else NO_ACTION
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (twoLines || block != null) spacing.listRowHeight else spacing.touchTarget)
            .thorFocus(focused.value, ThorSmTheme.shapes.control, restingBorder = colors.border)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .onKeyEvent { e ->
                if (e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown) {
                    onLeaveLeft()
                    true
                } else {
                    false
                }
            }
            .focusControl(focused, activate)
            .semantics { stateDescription = state }
            .onTap(onTap = activate)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        AppIcon(row.packageName)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            AppName(row, dimmed = block != null)
            val second = when {
                block != null -> blockText(block)
                twoLines -> rowDetails(row)
                else -> null
            }
            second?.let {
                Text(
                    it,
                    style = ThorSmTheme.type.caption,
                    color = if (block != null) colors.warning else colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(formatBytes(row.app.bytes), style = ThorSmTheme.type.label, color = colors.textSecondary)
    }
}

/** The app's name, or its package in monospace when ThorSM can't see a name. */
@Composable
private fun AppName(row: AppRow, dimmed: Boolean) {
    val subtitle = ThorSmTheme.type.subtitle
    val style = if (row.named) subtitle else subtitle.copy(fontFamily = ThorSmTheme.type.mono.fontFamily)
    val color = if (dimmed) ThorSmTheme.colors.textTertiary else ThorSmTheme.colors.textPrimary
    Text(row.label, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** "gamehub.lite · Last backup Dec 9, 2026, 10:21 PM", or "Never backed up" after the package. */
@Composable
private fun rowDetails(row: AppRow): String {
    val last = row.lastBackup?.let { stringResource(R.string.app_backups_row_last, backupTime(it)) }
        ?: stringResource(R.string.app_backups_row_never)
    return if (row.named) stringResource(R.string.app_backups_row_details, row.packageName, last) else last
}

/** Why an app can't be backed up, short. */
@Composable
fun blockText(block: AppBlock): String = stringResource(
    when (block) {
        AppBlock.THORSM -> R.string.app_backups_block_thorsm
        AppBlock.SHARED_UID -> R.string.app_backups_block_shared
    },
)

/** When [backup] was made, as a date and time; Unknown when SaveScript didn't say. */
@Composable
fun backupTime(backup: AppBackup): String =
    backup.time.takeIf { it > 0 }?.let { formatDateTime(localTime(it)) } ?: stringResource(R.string.value_unknown)

private val NO_ACTION: () -> Unit = {}

@ThemePreviews
@Composable
private fun AppBackupRowsPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
            PreviewAppBackups.rows.forEach { row ->
                AppBackupRow(row, twoLines = true, onBackUp = {}, onFocused = {}, onLeaveLeft = {})
            }
        }
    }
}

@ThemePreviews
@Composable
private fun AppBackupRowsOneLinePreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
            PreviewAppBackups.rows.forEach { row ->
                AppBackupRow(row, twoLines = false, onBackUp = {}, onFocused = {}, onLeaveLeft = {})
            }
        }
    }
}
