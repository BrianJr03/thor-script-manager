package jr.brian.thorsm.ui.tools

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.ResolveInfoFlags
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.report.DeviceFacts
import jr.brian.thorsm.data.report.DeviceReportBuilder
import jr.brian.thorsm.data.report.DeviceReportStrings
import jr.brian.thorsm.data.report.ReportBrowser

/** Send device report's action for the Report card: null when the script asks for no device reports or none was run. */
@Composable
internal fun deviceReportSender(state: ToolsUiState, onIntent: (ToolsIntent) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val url = state.snapshot.profile.deviceReportUrl ?: return null
    val report = state.report ?: return null
    return { onIntent(ToolsIntent.DeviceReportSent(sendDeviceReport(context, url, report.text))) }
}

/**
 * Opens the script's device report issue ([baseUrl]) in the browser, filled in from [report]. The full report always
 * goes on the clipboard too: the link may be trimmed, or the browser may hand github.com links to the GitHub app, which
 * drops the title and body. Nothing is posted: the user submits it. Returns the note the Report card shows.
 */
fun sendDeviceReport(context: Context, baseUrl: String, report: String): UiText {
    val link = DeviceReportBuilder.build(baseUrl, report, deviceFacts(context), deviceReportStrings(context))
    val view = Intent(Intent.ACTION_VIEW, link.url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    browserPackage(context)?.let(view::setPackage)
    try {
        context.startActivity(view)
    } catch (e: ActivityNotFoundException) {
        AppLog.w(TAG, e) { "no browser for the device report link" }
        return UiText.Res(R.string.device_report_no_browser)
    }
    AppLog.i(TAG) { "device report link opened: ${link.url.length} chars, trimmed=${link.trimmed}" }
    val copied = runCatching {
        val clipboard = checkNotNull(context.getSystemService(ClipboardManager::class.java)) { "no clipboard" }
        clipboard.setPrimaryClip(ClipData.newPlainText(link.title, link.fullReport))
    }.onFailure { AppLog.w(TAG, it) { "could not copy the full report" } }.isSuccess
    return UiText.Res(deviceReportNote(copied = copied, trimmed = link.trimmed))
}

/** The Report card's note once the link opened: whether the full report was [copied] and the link [trimmed]. */
@StringRes
internal fun deviceReportNote(copied: Boolean, trimmed: Boolean): Int = when {
    !copied -> R.string.device_report_clipboard_failed
    trimmed -> R.string.device_report_opened_clipboard
    else -> R.string.device_report_opened
}

/** The browser to open the link in, or null to leave it to the system (no browser found). */
private fun browserPackage(context: Context): String? {
    val probe = Intent(Intent.ACTION_VIEW, ReportBrowser.PROBE_URL.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    val chosen = runCatching {
        val pm = context.packageManager
        val default = pm.resolveActivity(probe, ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        val browsers = pm.queryIntentActivities(probe, ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
            .map { it.activityInfo.packageName }
            .distinct()
        ReportBrowser.choose(default?.activityInfo?.packageName, browsers)
    }.onFailure { AppLog.w(TAG, it) { "could not look up a browser" } }.getOrNull()
    AppLog.i(TAG) { "device report browser: ${chosen ?: "none, using the system default"}" }
    return chosen
}

private fun deviceFacts(context: Context): DeviceFacts {
    val totalKb = runCatching {
        val info = ActivityManager.MemoryInfo()
        checkNotNull(context.getSystemService(ActivityManager::class.java)).getMemoryInfo(info)
        info.totalMem / BYTES_PER_KB
    }.onFailure { AppLog.w(TAG, it) { "total RAM unknown" } }.getOrNull()
    return DeviceFacts(Build.MANUFACTURER, Build.MODEL, totalKb)
}

private fun deviceReportStrings(context: Context) = DeviceReportStrings(
    title = context.getString(R.string.device_report_issue_title),
    headingDevice = context.getString(R.string.device_report_heading_device),
    headingPackage = context.getString(R.string.device_report_heading_package),
    headingHow = context.getString(R.string.device_report_heading_how),
    headingReport = context.getString(R.string.device_report_heading_report),
    howPrompt = context.getString(R.string.device_report_how_prompt),
    ramGb = context.getString(R.string.device_report_ram_gb),
    packageZip = context.getString(R.string.device_report_package_zip),
    packageVersion = context.getString(R.string.device_report_package_version),
    modePlus = context.getString(R.string.device_report_mode_plus),
    modeBasic = context.getString(R.string.device_report_mode_basic),
    unknown = context.getString(R.string.device_report_unknown),
    trimmedNote = context.getString(R.string.device_report_trimmed_note),
    trimmedEnd = context.getString(R.string.device_report_trimmed_end),
)

private const val BYTES_PER_KB = 1024L
private const val TAG = "DeviceReport"
