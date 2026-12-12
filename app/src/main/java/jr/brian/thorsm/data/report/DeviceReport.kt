package jr.brian.thorsm.data.report

import java.net.URLEncoder
import java.util.Locale
import kotlin.math.ceil
import kotlin.text.Charsets.UTF_8

/** What ThorSM knows about the device itself, for when the report doesn't say. Blank or null when unknown. */
data class DeviceFacts(val manufacturer: String?, val model: String?, val totalRamKb: Long?)

/**
 * The words of a device report, from string resources so they stay translatable. The format strings take positional
 * args (`%1$s`) and are filled with [String.format].
 */
data class DeviceReportStrings(
    /** `%1$s` the device line, `%2$s` the package line. */
    val title: String,
    val headingDevice: String,
    val headingPackage: String,
    val headingHow: String,
    val headingReport: String,
    /** Left under How it went for the user to replace. */
    val howPrompt: String,
    /** `%1$d` the RAM in GB. */
    val ramGb: String,
    /** `%1$s` the zip, e.g. 16gb. */
    val packageZip: String,
    /** `%1$s` the script version. */
    val packageVersion: String,
    val modePlus: String,
    val modeBasic: String,
    val unknown: String,
    /** Above the report when it was cut to fit the link: the full report is on the clipboard. */
    val trimmedNote: String,
    /** The report's last line when it was cut to fit. */
    val trimmedEnd: String,
)

/** The issue link to open. When [trimmed], the body holds only part of the report and [fullReport] goes on the clipboard. */
data class DeviceReportLink(val url: String, val title: String, val trimmed: Boolean, val fullReport: String)

/**
 * Fills in a script's Device report issue template (AynRamScript's `device_report.md`: Device, Package, How it went,
 * Report file) from the script's report and [DeviceFacts], as a GitHub new-issue link. GitHub only takes a link of
 * about 8 KB, so when the whole report doesn't fit, the body keeps as many of its first lines as fit and says the
 * full report is on the clipboard.
 */
object DeviceReportBuilder {
    /** GitHub refuses new-issue links much longer than 8 KB; this leaves room for the browser and redirects. */
    const val MAX_URL_LENGTH = 8_000

    /** Marketed RAM sizes in GB; MemTotal is a little under the size on the box. */
    private val RAM_SIZES_GB = listOf(4, 6, 8, 12, 16, 24, 32)
    private const val KB_PER_GB = 1024L * 1024L

    private val MEM_TOTAL = Regex("""^MemTotal:\s*(\d+)\s*kB""", RegexOption.MULTILINE)
    private val INSTALLED = Regex("""^installed:.*$""", RegexOption.MULTILINE)
    private val VERSION = Regex("""\bVERSION=(\S+)""")
    private val TUNING = Regex("""\bTUNING=(\S+)""")
    private val LAST_START = Regex("""^last start:\s*(\S+)""", RegexOption.MULTILINE)
    private const val PROP_MANUFACTURER = "ro.product.manufacturer"
    private const val PROP_MODEL = "ro.product.model"
    private const val MODE_PLUS = "plus"
    private const val MODE_BASIC = "basic"
    private const val FENCE = "```"
    private const val SEPARATOR = ", "

    fun build(
        baseUrl: String,
        report: String,
        device: DeviceFacts,
        strings: DeviceReportStrings,
        maxUrlLength: Int = MAX_URL_LENGTH,
    ): DeviceReportLink {
        val text = report.trimEnd()
        val deviceLine = deviceLine(text, device, strings)
        val packageLine = packageLine(text, strings)
        val title = strings.title.fmt(deviceLine, packageLine)
        val head = buildString {
            append(strings.headingDevice).append('\n').append(deviceLine).append("\n\n")
            append(strings.headingPackage).append('\n').append(packageLine).append("\n\n")
            append(strings.headingHow).append('\n').append(strings.howPrompt).append("\n\n")
            append(strings.headingReport).append('\n')
        }
        val fence = fenceFor(text)
        fun url(body: String) = baseUrl + (if ('?' in baseUrl) "&" else "?") + "title=" + encode(title) + "&body=" + encode(body)
        fun whole() = head + fence + "\n" + text + "\n" + fence + "\n"
        fun cut(lines: Int) = head + strings.trimmedNote + "\n\n" + fence + "\n" +
            text.lineSequence().take(lines).joinToString("\n") + "\n" + strings.trimmedEnd + "\n" + fence + "\n"

        val full = url(whole())
        if (full.length <= maxUrlLength) return DeviceReportLink(full, title, trimmed = false, fullReport = text)
        // The link grows with every line kept, so the most lines that fit is a binary search.
        var low = 0
        var high = text.lineSequence().count() - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (url(cut(mid)).length <= maxUrlLength) low = mid else high = mid - 1
        }
        return DeviceReportLink(url(cut(low)), title, trimmed = true, fullReport = text)
    }

    /** `AYN Thor, 16 GB`: the device's own name, else the report's, and the RAM the report says, else the device's. */
    internal fun deviceLine(report: String, device: DeviceFacts, strings: DeviceReportStrings): String {
        val manufacturer = device.manufacturer.orNullIfBlank() ?: prop(report, PROP_MANUFACTURER)
        val model = device.model.orNullIfBlank() ?: prop(report, PROP_MODEL)
        val name = when {
            model == null -> manufacturer
            manufacturer == null || model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
        val ramKb = MEM_TOTAL.find(report)?.groupValues?.get(1)?.toLongOrNull() ?: device.totalRamKb?.takeIf { it > 0 }
        val ram = ramKb?.let { strings.ramGb.fmt(marketedGb(it)) }
        return listOfNotNull(name, ram).joinToString(SEPARATOR).ifEmpty { strings.unknown }
    }

    /** `16gb zip, Plus, version 8.6` from the report's state section; the parts it doesn't say are left out. */
    internal fun packageLine(report: String, strings: DeviceReportStrings): String {
        val installed = INSTALLED.find(report)?.value.orEmpty()
        val zip = TUNING.find(installed)?.groupValues?.get(1)
        val version = VERSION.find(installed)?.groupValues?.get(1)
        val mode = when (val raw = LAST_START.find(report)?.groupValues?.get(1)?.lowercase(Locale.ROOT)) {
            null -> null
            MODE_PLUS -> strings.modePlus
            MODE_BASIC -> strings.modeBasic
            else -> raw
        }
        return listOfNotNull(zip?.let { strings.packageZip.fmt(it) }, mode, version?.let { strings.packageVersion.fmt(it) })
            .joinToString(SEPARATOR)
            .ifEmpty { strings.unknown }
    }

    /** The smallest marketed size that holds [kb], or the GB rounded up past the largest. */
    internal fun marketedGb(kb: Long): Int {
        val gb = kb.toDouble() / KB_PER_GB
        return RAM_SIZES_GB.firstOrNull { it >= gb } ?: ceil(gb).toInt()
    }

    /** A code fence longer than any run of backticks in [text], so the report can't close it early. */
    internal fun fenceFor(text: String): String {
        var fence = FENCE
        while (fence in text) fence += "`"
        return fence
    }

    /** Spaces as `%20`: some browsers and GitHub's own forms read `+` literally. */
    internal fun encode(text: String): String = URLEncoder.encode(text, UTF_8).replace("+", "%20")

    private fun prop(report: String, name: String): String? =
        Regex("""^${Regex.escape(name)}=(.*)$""", RegexOption.MULTILINE).find(report)?.groupValues?.get(1)?.trim().orNullIfBlank()

    private fun String?.orNullIfBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    private fun String.fmt(vararg args: Any): String = String.format(Locale.ROOT, this, *args)
}

/**
 * Picks the browser for the device report link, so it doesn't go to an app that claims github.com links (the GitHub
 * app keeps only the template and drops the filled-in title and body).
 */
object ReportBrowser {
    /** A link only browsers answer, for finding them. */
    const val PROBE_URL = "https://example.com"

    /**
     * The package to open the link in: [defaultPackage] (what a plain https link resolves to) when it is one of
     * [browsers], so a browser the user chose and not the system chooser. Otherwise the first of [browsers], or null
     * when there is none.
     */
    fun choose(defaultPackage: String?, browsers: List<String>): String? =
        defaultPackage?.takeIf { it in browsers } ?: browsers.firstOrNull()
}
