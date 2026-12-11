package jr.brian.thorsm.ui.tools

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ReportText
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlinx.coroutines.launch
import java.io.File

/**
 * Run the script's report, which it writes to [reportFile], or open the last one. Shown in Tools. With
 * [onSendDeviceReport] (a script that asks for device reports) and a report, it also offers Send device report;
 * [deviceReportNote] says what that did.
 */
@Composable
fun ReportCard(
    reportFile: String,
    enabled: Boolean,
    hasReport: Boolean,
    onReport: () -> Unit,
    onView: () -> Unit,
    modifier: Modifier = Modifier,
    reportButton: FocusRequester? = null,
    onSendDeviceReport: (() -> Unit)? = null,
    deviceReportNote: UiText? = null,
) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier) {
        Text(stringResource(R.string.tools_report_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.tools_report_body, reportFile), style = ThorSmTheme.type.body, color = colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm)) {
            ThorButton(
                stringResource(R.string.command_report), onReport, Modifier.testTag(ToolsTags.RUN_REPORT),
                kind = ButtonKind.Primary, enabled = enabled, focusRequester = reportButton,
            )
            if (hasReport) ThorButton(stringResource(R.string.tools_report_view), onView, Modifier.testTag(ToolsTags.VIEW_REPORT))
            if (hasReport && onSendDeviceReport != null) {
                ThorButton(
                    stringResource(R.string.device_report_send), onSendDeviceReport, Modifier.testTag(ToolsTags.SEND_DEVICE_REPORT),
                    icon = Icons.AutoMirrored.Filled.Send,
                )
            }
        }
        deviceReportNote?.let { Text(it.resolve(), style = ThorSmTheme.type.body, color = colors.textSecondary) }
    }
}

/**
 * The report, full height. The text box takes focus so D-pad up/down scroll it a step at a time; B / Back closes.
 * [shareError] shows under the title when Share failed. Left from the text or Share goes to the rail ([onLeaveLeft]).
 */
@Composable
fun ReportViewer(
    report: ReportText,
    shareError: UiText?,
    onShare: () -> Unit,
    onClose: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focusManager = LocalFocusManager.current
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val textFocus = remember { FocusRequester() }
    val focused = focusState()
    val stepPx = with(LocalDensity.current) { spacing.chartHeight.toPx() }
    BackHandler(onBack = onClose)
    LaunchedEffect(report) { textFocus.requestFocusOrLog(TAG) { "the report text" } }
    // Left moves to the control beside it; with none (the text, Share), back to the rail.
    val leftToRail = Modifier.onKeyEvent { e ->
        if (e.key != Key.DirectionLeft) return@onKeyEvent false
        if (e.type == KeyEventType.KeyDown && !focusManager.moveFocus(FocusDirection.Left)) onLeaveLeft()
        true
    }
    Column(modifier.fillMaxSize().then(leftToRail).padding(spacing.xl), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(stringResource(R.string.report_title, report.folder), style = ThorSmTheme.type.title, color = colors.textPrimary, modifier = Modifier.weight(1f))
            ThorButton(stringResource(R.string.action_share), onShare, Modifier.testTag(ToolsTags.REPORT_SHARE), icon = Icons.Filled.Share)
            ThorButton(stringResource(R.string.action_close), onClose, Modifier.testTag(ToolsTags.REPORT_CLOSE))
        }
        shareError?.let { Text(it.resolve(), style = ThorSmTheme.type.body, color = colors.danger) }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .thorFocus(focused.value, ThorSmTheme.shapes.card)
                .focusRequester(textFocus)
                .testTag(ToolsTags.REPORT_TEXT)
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

/**
 * Opens the share sheet for the report [file]. False when it can't, which is logged.
 * The link also goes in clipData so the read grant reaches the share sheet itself, which needs it for the preview.
 */
fun shareReport(context: Context, file: File): Boolean = shareFile(context, file, MIME_TEXT, context.getString(R.string.report_share_title))

/**
 * Opens the share sheet titled [chooserTitle] for [file] (under a FileProvider path) as [mime]. False when it can't,
 * which is logged. The link also goes in clipData so the read grant reaches the share sheet itself.
 */
fun shareFile(context: Context, file: File, mime: String, chooserTitle: String): Boolean =
    runCatching {
        check(file.isFile) { "no file at $file" }
        val uri = FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(file.name, uri) }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }.onFailure { AppLog.w(TAG, it) { "share failed for $file" } }.isSuccess

const val FILE_PROVIDER_SUFFIX = ".files"
private const val MIME_TEXT = "text/plain"
private const val TAG = "Report"

@ThemePreviews
@Composable
private fun ReportViewerPreview() {
    PreviewSurface {
        ReportViewer(PREVIEW_REPORT, shareError = null, onShare = {}, onClose = {}, onLeaveLeft = {})
    }
}

@ThemePreviews
@Composable
private fun ReportViewerShareFailedPreview() {
    PreviewSurface {
        ReportViewer(
            PREVIEW_REPORT,
            shareError = UiText.Res(R.string.report_share_failed, listOf(PREVIEW_REPORT.folder)),
            onShare = {},
            onClose = {},
            onLeaveLeft = {},
        )
    }
}

private val PREVIEW_REPORT = ReportText("8.3-16gb", "AYNRAMSCRIPT report, 2026-12-07 11:12:30\n\n== state\nrunning (pid 28149)", 0)

@ThemePreviews
@Composable
private fun ReportCardPreview() {
    PreviewSurface { ReportCard("dropcache_report.txt", enabled = true, hasReport = true, onReport = {}, onView = {}) }
}

@ThemePreviews
@Composable
private fun ReportCardDeviceReportPreview() {
    PreviewSurface {
        ReportCard(
            "dropcache_report.txt", enabled = true, hasReport = true, onReport = {}, onView = {},
            onSendDeviceReport = {}, deviceReportNote = UiText.Res(R.string.device_report_opened_clipboard),
        )
    }
}
