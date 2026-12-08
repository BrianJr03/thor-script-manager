package jr.brian.thorsm.ui.tools

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.ReportText
import jr.brian.thorsm.data.apps.AppEntry
import jr.brian.thorsm.ui.CommandDialogs
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlUiState
import jr.brian.thorsm.ui.OutcomeBanner
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.FocusCard
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.SectionPane
import kotlinx.coroutines.launch
import java.io.File

/** Report and Apps tools for the active (or last run) version. */
@Composable
fun ToolsScreen(
    state: ToolsUiState,
    control: ControlUiState,
    onIntent: (ToolsIntent) -> Unit,
    onControl: (ControlIntent) -> Unit,
    reportFile: (String) -> File,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val report = state.report
    val apps = state.local.apps
    // The report viewer and the apps picker replace this pane, taking the focused button with them. Focus goes back to
    // the button that opened them, so the gamepad never ends up with nothing focused.
    val reportButton = remember { FocusRequester() }
    val appsButton = remember { FocusRequester() }
    var returnFocus by remember { mutableStateOf<FocusRequester?>(null) }
    when {
        state.local.showReport && report != null -> {
            returnFocus = reportButton
            ReportViewer(
                report = report,
                onShare = { shareReport(context, reportFile(report.folder)) },
                onClose = { onIntent(ToolsIntent.CloseReport) },
                modifier = modifier,
            )
        }
        apps != null -> {
            returnFocus = appsButton
            AppsPickerPane(apps, onIntent, onLeaveLeft, modifier)
        }
        else -> {
            ToolsHome(state, control, onIntent, onControl, onLeaveLeft, reportButton, appsButton, modifier)
            returnFocus?.let { target ->
                LaunchedEffect(target) {
                    runCatching { target.requestFocus() }
                    returnFocus = null
                }
            }
        }
    }
    CommandDialogs(control, onControl)
}

@Composable
private fun ToolsHome(
    state: ToolsUiState,
    control: ControlUiState,
    onIntent: (ToolsIntent) -> Unit,
    onControl: (ControlIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    reportButton: FocusRequester,
    appsButton: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val folder = state.folder
    val busy = state.snapshot.busy != null
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SectionHeader(
            stringResource(R.string.tools_title),
            subtitle = folder?.let { stringResource(R.string.tools_subtitle, it) } ?: stringResource(R.string.tools_no_version),
        )
        control.snapshot.lastOutcome?.let { OutcomeBanner(it, onDismiss = { onControl(ControlIntent.DismissOutcome) }) }
        state.local.message?.let { message ->
            ControlsCard {
                Text(message.resolve(), style = ThorSmTheme.type.body, color = colors.danger)
                ThorButton(stringResource(R.string.action_dismiss), { onIntent(ToolsIntent.DismissMessage) })
            }
        }
        ControlsCard {
            Text(stringResource(R.string.tools_report_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            Text(stringResource(R.string.tools_report_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
                ThorButton(
                    stringResource(R.string.command_report), { onIntent(ToolsIntent.RunReport) },
                    kind = ButtonKind.Primary, enabled = folder != null && !busy, focusRequester = reportButton,
                )
                if (state.report != null) ThorButton(stringResource(R.string.tools_report_view), { onIntent(ToolsIntent.OpenReport) })
            }
        }
        ControlsCard {
            Text(stringResource(R.string.tools_apps_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
            Text(stringResource(R.string.tools_apps_body), style = ThorSmTheme.type.body, color = colors.textSecondary)
            ThorButton(
                stringResource(R.string.tools_apps_open), { onIntent(ToolsIntent.OpenApps) },
                kind = ButtonKind.Primary, enabled = folder != null && !busy, focusRequester = appsButton,
            )
        }
    }
}

/**
 * The report, full height. The text box takes focus so D-pad up/down scroll it a step at a time; B / Back closes.
 */
@Composable
fun ReportViewer(report: ReportText, onShare: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val textFocus = remember { FocusRequester() }
    val focused = focusState()
    val stepPx = with(LocalDensity.current) { spacing.chartHeight.toPx() }
    BackHandler(onBack = onClose)
    LaunchedEffect(report) { runCatching { textFocus.requestFocus() } }
    Column(modifier.fillMaxSize().padding(spacing.xl), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(stringResource(R.string.report_title, report.folder), style = ThorSmTheme.type.title, color = colors.textPrimary, modifier = Modifier.weight(1f))
            ThorButton(stringResource(R.string.action_share), onShare, icon = Icons.Filled.Share)
            ThorButton(stringResource(R.string.action_close), onClose)
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.surface, ThorSmTheme.shapes.card)
                .border(
                    if (focused.value) spacing.focusRing else spacing.border,
                    if (focused.value) colors.focusRing else colors.border,
                    ThorSmTheme.shapes.card,
                )
                .focusRequester(textFocus)
                .onKeyEvent { e ->
                    val delta = when (e.key) {
                        Key.DirectionDown -> stepPx
                        Key.DirectionUp -> -stepPx
                        else -> return@onKeyEvent false
                    }
                    // At the top, Up leaves the text for the buttons.
                    if (delta < 0 && scroll.value == 0) return@onKeyEvent false
                    if (e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(delta) }
                    true
                }
                .focusControl(focused) {}
                .verticalScroll(scroll)
                .padding(spacing.lg),
        ) {
            Text(report.text, style = ThorSmTheme.type.mono, color = colors.textPrimary)
        }
        GamepadHints(
            listOf(
                GamepadHint(stringResource(R.string.glyph_dpad), stringResource(R.string.hint_scroll)),
                GamepadHint(stringResource(R.string.glyph_b), stringResource(R.string.hint_close)),
            ),
        )
    }
}

@Composable
private fun AppsPickerPane(picker: AppsPicker, onIntent: (ToolsIntent) -> Unit, onLeaveLeft: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val closeButton = remember { FocusRequester() }
    val firstApp = remember { FocusRequester() }
    BackHandler { onIntent(ToolsIntent.CloseApps) }
    // Focus starts on Close (Save waits for the list), then moves to the first app once the list is in.
    LaunchedEffect(Unit) { runCatching { closeButton.requestFocus() } }
    LaunchedEffect(picker.loading) { if (!picker.loading) runCatching { firstApp.requestFocus() } }
    SectionPane(onLeaveLeft, sectionHints(), modifier) {
        SectionHeader(stringResource(R.string.apps_title), subtitle = stringResource(R.string.apps_subtitle, picker.folder))
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            ThorButton(stringResource(R.string.apps_save), { onIntent(ToolsIntent.SaveApps) }, kind = ButtonKind.Primary, enabled = !picker.loading)
            ThorButton(stringResource(R.string.action_close), { onIntent(ToolsIntent.CloseApps) }, focusRequester = closeButton)
        }
        if (picker.saved) {
            ControlsCard {
                Text(stringResource(R.string.apps_saved), style = ThorSmTheme.type.body, color = colors.success)
                ThorButton(stringResource(R.string.apps_restart), { onIntent(ToolsIntent.Restart) }, kind = ButtonKind.Ram)
            }
        }
        if (picker.notInstalled.isNotEmpty()) {
            InfoCard {
                Text(
                    pluralStringResource(R.plurals.apps_not_installed, picker.notInstalled.size, picker.notInstalled.joinToString()),
                    style = ThorSmTheme.type.body,
                    color = colors.warning,
                )
            }
        }
        if (picker.loading) {
            Text(stringResource(R.string.apps_loading), style = ThorSmTheme.type.body, color = colors.textSecondary)
        } else if (picker.installed.isEmpty()) {
            Text(stringResource(R.string.apps_empty), style = ThorSmTheme.type.body, color = colors.textSecondary)
        }
        picker.installed.forEachIndexed { index, app ->
            AppRow(
                app = app,
                checked = app.packageName in picker.selected,
                onToggle = { onIntent(ToolsIntent.ToggleApp(app.packageName)) },
                modifier = if (index == 0) Modifier.focusRequester(firstApp) else Modifier,
            )
        }
    }
}

@Composable
fun AppRow(app: AppEntry, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    FocusCard(onToggle, modifier.fillMaxWidth(), highlighted = checked) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Icon(
                imageVector = if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                contentDescription = stringResource(if (checked) R.string.apps_watched else R.string.apps_not_watched),
                tint = if (checked) colors.ram else colors.textSecondary,
            )
            AppIcon(app.packageName)
            Column(Modifier.weight(1f)) {
                Text(app.label, style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
                if (app.label != app.packageName) {
                    Text(app.packageName, style = ThorSmTheme.type.caption, color = colors.textTertiary)
                }
            }
        }
    }
}

private fun shareReport(context: Context, file: File) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(MIME_TEXT)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, context.getString(R.string.report_share_title)))
    }.onFailure { AppLog.w(TAG, it) { "share failed for $file" } }
}

const val FILE_PROVIDER_SUFFIX = ".files"
private const val MIME_TEXT = "text/plain"
private const val TAG = "ToolsScreen"

@ThemePreviews
@Composable
private fun AppRowPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            AppRow(AppEntry("com.droiddeck.launcher", "DroidDeck"), checked = true, onToggle = {})
            AppRow(AppEntry("org.ppsspp.ppsspp", "org.ppsspp.ppsspp"), checked = false, onToggle = {})
        }
    }
}

@ThemePreviews
@Composable
private fun ReportViewerPreview() {
    PreviewSurface {
        ReportViewer(ReportText("8.3-16gb", "AYNRAMSCRIPT report, 2026-12-07 11:12:30\n\n== state\nrunning (pid 28149)", 0), {}, {})
    }
}
