package jr.brian.thorsm.ui.uninstall

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.OutcomeBanner
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.SectionPane

/** The last rail section: what uninstalling does, and the button for it (confirmed in a dialog). */
@Composable
fun UninstallScreen(
    state: ControlUiState,
    onIntent: (ControlIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot
    val target = snapshot.targetFolder
    var confirm by remember { mutableStateOf(false) }
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SectionHeader(stringResource(R.string.section_uninstall), subtitle = stringResource(R.string.uninstall_subtitle))
        snapshot.lastOutcome?.let { OutcomeBanner(it, state.appNames, onDismiss = { onIntent(ControlIntent.DismissOutcome) }) }
        if (target == null) {
            InfoCard {
                Text(stringResource(R.string.uninstall_nothing), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
            }
        } else {
            UninstallCard(target, enabled = snapshot.busy == null, onUninstall = { confirm = true })
        }
    }
    val uninstall = snapshot.profile.command(AynRamScriptCommands.UNINSTALL.id)
    if (confirm && target != null && uninstall != null) {
        ThorDialog(
            title = stringResource(R.string.uninstall_title),
            confirm = DialogAction(
                stringResource(R.string.command_uninstall),
                {
                    confirm = false
                    onIntent(ControlIntent.Run(target, uninstall))
                },
                ButtonKind.Danger,
            ),
            dismiss = DialogAction(stringResource(R.string.action_cancel), { confirm = false }),
            onDismiss = { confirm = false },
        ) {
            DialogText(stringResource(R.string.uninstall_body))
        }
    }
    CommandDialogs(state, onIntent)
}

@Composable
fun UninstallCard(folder: String, enabled: Boolean, onUninstall: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier) {
        Text(stringResource(R.string.uninstall_card_title, folder), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.uninstall_description), style = ThorSmTheme.type.body, color = colors.textSecondary)
        ThorButton(stringResource(R.string.command_uninstall), onUninstall, kind = ButtonKind.Danger, enabled = enabled)
    }
}

@ThemePreviews
@Composable
private fun UninstallScreenPreview() {
    PreviewSurface { UninstallScreen(ControlUiState(PreviewData.snapshot), {}, {}) }
}
