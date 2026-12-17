package jr.brian.thorsm.ui.tools.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.sync.SyncMember
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.focus.focusWhenShown
import jr.brian.thorsm.ui.theme.BottomScreenPreviews
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * A sync conflict: both apps of a group have new progress for [game], or ([smallerApp] set) SaveScript held a copy
 * whose save looked smaller. Shows each of [members] side by side (app, last played, size); [onPick] gets the emulator
 * id of the save to keep, which `sync request` copies into the other app. When that save looks smaller ([shrinkPick]),
 * the warning asks first and [onConfirmShrink] runs the copy. [appNames] is what to call each emulator id (one without
 * a name shows as it is). [busy] disables the choices while a request runs.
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
    smallerApp: String? = null,
    shrinkPick: String? = null,
    onConfirmShrink: () -> Unit = {},
) {
    val spacing = ThorSmTheme.spacing
    val newest = members.filter { it.liveMtime != null }.maxByOrNull { it.liveMtime ?: 0 }?.takeIf { members.size > 1 }
    val nameOf = { id: String -> appNames[id] ?: id }
    val confirm = remember { FocusRequester() }
    val keeps = remember(members.map { it.emulator }) { members.associate { it.emulator to FocusRequester() } }
    ShrinkFocusEffect(shrinkPick, confirm, keeps)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        SectionHeader(stringResource(R.string.sync_conflict_title), compact = true, subtitle = game)
        val body = smallerApp?.let { stringResource(R.string.sync_conflict_body_shrink, nameOf(it), game) }
            ?: stringResource(R.string.sync_conflict_body, game)
        Text(body, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            members.forEach { member ->
                val copying = busy && picking == member.emulator
                SyncSaveCard(
                    appName = nameOf(member.emulator),
                    lastPlayed = member.liveMtime,
                    bytes = member.liveBytes,
                    action = stringResource(if (copying) R.string.sync_conflict_copying else R.string.sync_conflict_keep),
                    onAction = { onPick(member.emulator) },
                    modifier = Modifier.weight(1f),
                    badge = when {
                        !member.installed -> SyncSaveBadge.NOT_INSTALLED
                        member.liveBytes == null -> SyncSaveBadge.NO_SAVE
                        member == newest -> SyncSaveBadge.PLAYED_LAST
                        else -> null
                    },
                    enabled = !busy && member.installed && member.liveBytes != null,
                    picked = shrinkPick == member.emulator || copying,
                    smaller = shrinkPick == member.emulator,
                    actionTag = SyncConflictTags.keep(member.emulator),
                    actionFocus = keeps[member.emulator],
                )
            }
        }
        shrinkPick?.let { from ->
            val to = members.filter { it.emulator != from }.joinToString { nameOf(it.emulator) }
            SyncShrinkWarning(nameOf(from), to, onConfirmShrink, enabled = !busy, confirmFocus = confirm)
        }
        ThorButton(stringResource(R.string.action_cancel), onCancel, Modifier.testTag(SyncConflictTags.CANCEL), enabled = !busy)
    }
}

/** Focus goes to Copy it anyway when the warning opens, and back to the picked save's button when it closes. */
@Composable
private fun ShrinkFocusEffect(shrinkPick: String?, confirm: FocusRequester, keeps: Map<String, FocusRequester>) {
    val last = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(shrinkPick) {
        val closed = last.value
        last.value = shrinkPick
        when {
            shrinkPick != null -> confirm.focusWhenShown(TAG) { "Copy it anyway" }
            closed != null -> keeps[closed]?.focusWhenShown(TAG) { "the picked save's Keep this save" }
        }
    }
}

object SyncConflictTags {
    const val CANCEL = "sync_conflict_cancel"

    fun keep(emulator: String): String = "sync_conflict_keep_$emulator"
}

private const val TAG = "SyncConflictPane"
private const val PREVIEW_NOW_S = 1_796_874_045L
private const val PREVIEW_HOUR_S = 3_600L
private val PREVIEW_MEMBERS = listOf(
    SyncMember("bananative", "0100ABCD12345000", installed = true, PREVIEW_NOW_S - 5 * PREVIEW_HOUR_S, 2_097_152, changedSinceSync = true),
    SyncMember("asterwake", "0100ABCD12345000", installed = true, PREVIEW_NOW_S, 2_359_296, changedSinceSync = true),
)
private val PREVIEW_SHRINK = listOf(
    SyncMember("bananative", "0400C3F00006E000", installed = true, PREVIEW_NOW_S - 120 * PREVIEW_HOUR_S, 10_485_760, changedSinceSync = false),
    SyncMember("asterwake", "0400C3F00006E000", installed = true, PREVIEW_NOW_S, 1_468_006, changedSinceSync = true),
)
private val PREVIEW_NAMES = mapOf("bananative" to "Banana Native", "asterwake" to "Asterwake")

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

@ThemePreviews
@BottomScreenPreviews
@Composable
private fun SyncConflictShrinkPreview() {
    PreviewSurface {
        SyncConflictPane(
            "Mario Kart World", PREVIEW_SHRINK, PREVIEW_NAMES, onPick = {}, onCancel = {},
            smallerApp = "asterwake", shrinkPick = "asterwake",
        )
    }
}
