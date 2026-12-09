package jr.brian.thorsm.ui.trust

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jr.brian.thorsm.MainActivity
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.integrity.TrustRequest
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.ui.PreviewData
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.DialogAction
import jr.brian.thorsm.ui.components.DialogText
import jr.brian.thorsm.ui.components.ThorDialog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.TopSection

/**
 * Asks whether to trust a version ThorSM didn't install, when a command is about to run it. Both screens host it, like
 * the other command dialogs; an answer on either closes both. Reinstall brings the top screen to the script's page in
 * Browse.
 */
@Composable
fun TrustPromptRoute(modifier: Modifier = Modifier) {
    val vm: TrustPromptViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    state.request?.let { request ->
        TrustPromptDialog(
            request = request,
            onTrust = { vm.onIntent(TrustPromptIntent.Trust) },
            onReinstall = {
                vm.onIntent(TrustPromptIntent.Reinstall)
                openBrowse(context, request.profileId)
            },
            onCancel = { vm.onIntent(TrustPromptIntent.Cancel) },
            modifier = modifier,
        )
    }
}

/** "ThorSM didn't install these files. Trust them?" with Cancel (focused first), Reinstall and Trust. */
@Composable
fun TrustPromptDialog(
    request: TrustRequest,
    onTrust: () -> Unit,
    onReinstall: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ThorDialog(
        title = stringResource(R.string.trust_title),
        confirm = DialogAction(stringResource(R.string.trust_confirm), onTrust, ButtonKind.Primary),
        onDismiss = onCancel,
        modifier = modifier,
        dismiss = DialogAction(stringResource(R.string.action_cancel), onCancel),
        extra = DialogAction(stringResource(R.string.trust_reinstall), onReinstall),
        focusDismiss = true,
    ) {
        DialogText(stringResource(R.string.trust_body, request.scriptName, request.folder))
        Text(request.path, style = ThorSmTheme.type.mono, color = ThorSmTheme.colors.ram)
        DialogText(stringResource(R.string.trust_choices, request.scriptName))
    }
}

/** The script's page in Browse on the top screen, also when asked from the bottom screen. */
private fun openBrowse(context: Context, profileId: String) {
    val intent = MainActivity.openSectionIntent(context, TopSection.BROWSE, browseProfileId = profileId)
    runCatching { MainActivity.startOnTopScreen(context, intent) }
        .onFailure { AppLog.w(TAG, it) { "cannot open Browse for $profileId" } }
}

private const val TAG = "TrustPrompt"

@ThemePreviews
@Composable
private fun TrustPromptDialogPreview() {
    val version = PreviewData.versions.first()
    PreviewSurface {
        TrustPromptDialog(
            TrustRequest(AynRamScriptProfile.id, AynRamScriptProfile.name, version.folderName, version.shellPath),
            onTrust = {},
            onReinstall = {},
            onCancel = {},
        )
    }
}
