package jr.brian.thorsm.ui.tools.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.sync.SyncMember
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.formatDateTime
import jr.brian.thorsm.ui.snapshots.localTime
import jr.brian.thorsm.ui.theme.BottomScreenPreviews
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * A sync conflict: both apps of a group have new progress for [game]. Shows each of [members] side by side (app, last
 * played, size); [onPick] gets the emulator id of the save to keep, which `sync request` copies into the other app.
 * [appNames] is what to call each emulator id (one without a name shows as it is). [busy] disables the choices while a
 * request runs.
 */
@Composable
fun SyncConflictPane(
    game: String,
    members: List<SyncMember>,
    appNames: Map<String, String>,
    onPick: (emulator: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    picking: String? = null,
) {
    val spacing = ThorSmTheme.spacing
    val newest = members.filter { it.liveMtime != null }.maxByOrNull { it.liveMtime ?: 0 }?.takeIf { members.size > 1 }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        SectionHeader(stringResource(R.string.sync_conflict_title), compact = true, subtitle = game)
        Text(stringResource(R.string.sync_conflict_body, game), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            members.forEach { member ->
                SyncSaveCard(
                    member = member,
                    appName = appNames[member.emulator] ?: member.emulator,
                    playedLast = member == newest,
                    enabled = !busy,
                    onKeep = { onPick(member.emulator) },
                    modifier = Modifier.weight(1f),
                    copying = busy && picking == member.emulator,
                )
            }
        }
        ThorButton(stringResource(R.string.action_cancel), onCancel, Modifier.testTag(SyncConflictTags.CANCEL), enabled = !busy)
    }
}

/** One app's save: its name, Played last on the newer one, when it was last played, its size, and Keep this save. */
@Composable
fun SyncSaveCard(
    member: SyncMember,
    appName: String,
    playedLast: Boolean,
    enabled: Boolean,
    onKeep: () -> Unit,
    modifier: Modifier = Modifier,
    copying: Boolean = false,
) {
    val colors = ThorSmTheme.colors
    val unknown = stringResource(R.string.value_unknown)
    val hasSave = member.installed && member.liveBytes != null
    ControlsCard(modifier) {
        Text(appName, style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        when {
            !member.installed -> StatusPill(stringResource(R.string.sync_conflict_not_installed), colors.danger)
            member.liveBytes == null -> StatusPill(stringResource(R.string.sync_conflict_no_save), colors.textTertiary)
            playedLast -> StatusPill(stringResource(R.string.sync_conflict_played_last), colors.success)
        }
        InfoRow(stringResource(R.string.sync_conflict_last_played), member.liveMtime?.let { formatDateTime(localTime(it)) } ?: unknown)
        InfoRow(stringResource(R.string.sync_conflict_size), member.liveBytes?.let { formatBytes(it) } ?: unknown)
        ThorButton(
            stringResource(if (copying) R.string.sync_conflict_copying else R.string.sync_conflict_keep),
            onKeep,
            Modifier.fillMaxWidth().testTag(SyncConflictTags.keep(member.emulator)),
            kind = ButtonKind.Primary,
            enabled = enabled && hasSave,
        )
    }
}

object SyncConflictTags {
    const val CANCEL = "sync_conflict_cancel"

    fun keep(emulator: String): String = "sync_conflict_keep_$emulator"
}

private const val PREVIEW_NOW_S = 1_796_874_045L
private const val PREVIEW_HOUR_S = 3_600L
private val PREVIEW_MEMBERS = listOf(
    SyncMember("bananative", "0100ABCD12345000", installed = true, PREVIEW_NOW_S - 5 * PREVIEW_HOUR_S, 2_097_152, changedSinceSync = true),
    SyncMember("asterwake", "0100ABCD12345000", installed = true, PREVIEW_NOW_S, 2_359_296, changedSinceSync = true),
)
private val PREVIEW_NAMES = mapOf("bananative" to "Bananative", "asterwake" to "Asterwake")

@ThemePreviews
@BottomScreenPreviews
@Composable
private fun SyncConflictPanePreview() {
    PreviewSurface {
        SyncConflictPane("Super Mario Odyssey", PREVIEW_MEMBERS, PREVIEW_NAMES, onPick = {}, onCancel = {})
    }
}

@ThemePreviews
@Composable
private fun SyncConflictNotInstalledPreview() {
    PreviewSurface {
        val members = listOf(PREVIEW_MEMBERS[0], PREVIEW_MEMBERS[1].copy(installed = false, liveMtime = null, liveBytes = null))
        SyncConflictPane("0100ABCD12345000", members, PREVIEW_NAMES, onPick = {}, onCancel = {})
    }
}
