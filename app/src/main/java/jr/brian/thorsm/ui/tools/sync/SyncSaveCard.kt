package jr.brian.thorsm.ui.tools.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.pillInRow
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.snapshots.localTime
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.formatBytes

/** A fact about one app's save, shown as a pill when the card isn't [picked][SyncSaveCard]. */
enum class SyncSaveBadge { NOT_INSTALLED, NO_SAVE, PLAYED_LAST }

/**
 * One app's save, for comparing two side by side: its app, last played and size, and [action] to pick it. A [picked]
 * card has an accent border and a Picked pill; a picked one that [smaller] (looks partial next to the other) turns
 * warning instead, so the risky choice reads at a glance. Played last stays neutral: newer isn't always the save to keep.
 */
@Composable
fun SyncSaveCard(
    appName: String,
    lastPlayed: Long?,
    bytes: Long?,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    badge: SyncSaveBadge? = null,
    enabled: Boolean = true,
    picked: Boolean = false,
    smaller: Boolean = false,
    actionKind: ButtonKind = ButtonKind.Primary,
    actionTag: String? = null,
    actionFocus: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    val unknown = stringResource(R.string.value_unknown)
    val border = when {
        picked && smaller -> colors.warning
        picked -> colors.accent
        else -> colors.border
    }
    ControlsCard(modifier, borderColor = border) {
        // The pill shares the name's line, so the two cards' rows stay level for comparing.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            Text(
                appName, Modifier.weight(1f), style = ThorSmTheme.type.subtitle, color = colors.textPrimary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            SaveCardPill(badge, picked, smaller)
        }
        InfoRow(stringResource(R.string.sync_conflict_last_played), lastPlayed?.let { formatDateTime(localTime(it)) } ?: unknown)
        InfoRow(stringResource(R.string.sync_conflict_size), bytes?.let { formatBytes(it) } ?: unknown)
        ThorButton(
            action,
            onAction,
            Modifier.fillMaxWidth().then(actionTag?.let { Modifier.testTag(it) } ?: Modifier),
            kind = actionKind,
            enabled = enabled,
            focusRequester = actionFocus,
        )
    }
}

/** Looks smaller or Picked on a picked card, else the [badge]. */
@Composable
private fun SaveCardPill(badge: SyncSaveBadge?, picked: Boolean, smaller: Boolean) {
    val colors = ThorSmTheme.colors
    val (text, color) = when {
        picked && smaller -> R.string.sync_looks_smaller to colors.warning
        picked -> R.string.sync_picked to colors.accent
        badge == SyncSaveBadge.NOT_INSTALLED -> R.string.sync_conflict_not_installed to colors.danger
        badge == SyncSaveBadge.NO_SAVE -> R.string.sync_conflict_no_save to colors.textTertiary
        badge == SyncSaveBadge.PLAYED_LAST -> R.string.sync_conflict_played_last to colors.textSecondary
        else -> return
    }
    StatusPill(stringResource(text), color, Modifier.pillInRow())
}

/**
 * The picked save looks smaller than the one it replaces: "[from]'s save looks smaller than [to]'s", in the warning
 * color, with Copy it anyway. Once [confirmed], the button gives way to a line saying Link copies it anyway.
 */
@Composable
fun SyncShrinkWarning(
    from: String,
    to: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    confirmed: Boolean = false,
    enabled: Boolean = true,
    confirmFocus: FocusRequester? = null,
) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier.fillMaxWidth(), borderColor = colors.warning) {
        Text(
            stringResource(R.string.sync_shrink_warning, from, to),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = ThorSmTheme.type.body,
            color = colors.warning,
        )
        if (confirmed) {
            Text(stringResource(R.string.sync_shrink_confirmed, from), style = ThorSmTheme.type.body, color = colors.textSecondary)
        } else {
            ThorButton(
                stringResource(R.string.sync_shrink_confirm), onConfirm, Modifier.testTag(SyncTags.SHRINK_CONFIRM),
                enabled = enabled, focusRequester = confirmFocus,
            )
        }
    }
}

private const val PREVIEW_NOW_S = 1_796_874_045L
private const val PREVIEW_MB = 1024L * 1024L

@ThemePreviews
@Composable
private fun SyncSaveCardStatesPreview() {
    PreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            SyncSaveCard(
                "Banana Native", PREVIEW_NOW_S - 400_000, 10 * PREVIEW_MB, stringResource(R.string.sync_use_save), {},
                Modifier.weight(1f), actionKind = ButtonKind.Secondary,
            )
            SyncSaveCard(
                "Asterwake", PREVIEW_NOW_S, 1_468_006, stringResource(R.string.sync_using_save), {},
                Modifier.weight(1f), picked = true, smaller = true,
            )
        }
    }
}

@ThemePreviews
@Composable
private fun SyncShrinkWarningPreview() {
    PreviewSurface { SyncShrinkWarning("Asterwake", "Banana Native", onConfirm = {}) }
}

@ThemePreviews
@Composable
private fun SyncShrinkWarningConfirmedPreview() {
    PreviewSurface { SyncShrinkWarning("Asterwake", "Banana Native", onConfirm = {}, confirmed = true) }
}
