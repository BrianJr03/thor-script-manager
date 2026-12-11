package jr.brian.thorsm.data.report

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
import kotlin.text.Charsets.UTF_8

class DeviceReportBuilderTest {
    private val base = requireNotNull(AynRamScriptProfile.deviceReportUrl)
    private val thor = DeviceFacts("AYN", "Thor", 15_500_000)

    @Test
    fun `only AynRamScript asks for device reports`() {
        assertEquals("https://github.com/asa07-salihg/AynRamScript/issues/new?template=device_report.md", base)
        assertNull(SaveScriptProfile.deviceReportUrl)
    }

    @Test
    fun `a short report fits whole, with every template part filled in`() {
        val link = DeviceReportBuilder.build(base, REPORT, thor, STRINGS)
        assertFalse(link.trimmed)
        assertTrue(link.url.length <= DeviceReportBuilder.MAX_URL_LENGTH)
        assertTrue(link.url.startsWith("$base&title="))
        assertEquals("Device report: AYN Thor, 16 GB, 16gb zip, Plus, version 8.9", link.title)
        assertEquals("Device report: AYN Thor, 16 GB, 16gb zip, Plus, version 8.9", query(link.url)["title"])
        val body = requireNotNull(query(link.url)["body"])
        assertEquals(
            "**Device**\nAYN Thor, 16 GB\n\n**Package**\n16gb zip, Plus, version 8.9\n\n**How it went**\n(How it went?)\n\n" +
                "**Report file**\n```\n${REPORT.trimEnd()}\n```\n",
            body,
        )
        assertEquals(REPORT.trimEnd(), link.fullReport)
    }

    @Test
    fun `a long report keeps its first lines, says it was trimmed, and stays under the limit`() {
        val log = (1..2_000).joinToString("\n") { "12-09 00:44:%02d drop %d freed %d kB".format(it % 60, it, it * 7) }
        val long = REPORT + "\n== log\n" + log
        val link = DeviceReportBuilder.build(base, long, thor, STRINGS)
        assertTrue(link.trimmed)
        assertTrue("${link.url.length}", link.url.length <= DeviceReportBuilder.MAX_URL_LENGTH)
        // Close to the limit: one more line wouldn't have fit.
        assertTrue("${link.url.length}", link.url.length > DeviceReportBuilder.MAX_URL_LENGTH - 200)
        val body = requireNotNull(query(link.url)["body"])
        assertTrue(body.contains("TRIMMED NOTE\n\n```\nAYNRAMSCRIPT report"))
        assertTrue(body.endsWith("\nTRIMMED END\n```\n"))
        assertTrue(body.contains("ro.product.model=Thor"))
        assertFalse(body.contains("drop 2000 "))
        assertEquals(long.trimEnd(), link.fullReport)
    }

    @Test
    fun `special characters and newlines are percent-encoded, spaces as 20`() {
        val report = "a & b = c?\n#1 100% done +more\n\"quoted\" <tag> ü"
        val link = DeviceReportBuilder.build(base, report, thor, STRINGS)
        val bodyParam = link.url.substringAfter("&body=")
        assertFalse(bodyParam.contains(' '))
        assertFalse(bodyParam.contains('+'))
        assertFalse(bodyParam.contains('\n'))
        assertFalse(bodyParam.contains('&'))
        assertFalse(bodyParam.contains('#'))
        assertTrue(bodyParam.contains("%0A"))
        assertTrue(bodyParam.contains("%20"))
        assertTrue(bodyParam.contains("%2B"))
        assertTrue(requireNotNull(query(link.url)["body"]).contains("```\n$report\n```"))
        // A valid URI as a whole.
        assertNotNull(URI(link.url))
    }

    @Test
    fun `a report with backtick fences gets a longer fence`() {
        val link = DeviceReportBuilder.build(base, "x ``` y", thor, STRINGS)
        assertTrue(requireNotNull(query(link.url)["body"]).contains("````\nx ``` y\n````"))
    }

    @Test
    fun `missing device fields come from the report, else say unknown`() {
        val noDevice = DeviceFacts(manufacturer = " ", model = null, totalRamKb = null)
        assertEquals("ayn Odin3, 16 GB", DeviceReportBuilder.deviceLine(ODIN_REPORT, noDevice, STRINGS))
        assertEquals("unknown", DeviceReportBuilder.deviceLine("no device here", noDevice, STRINGS))
        assertEquals("unknown", DeviceReportBuilder.packageLine("no state here", STRINGS))
        val link = DeviceReportBuilder.build(base, "no state here", noDevice, STRINGS)
        assertEquals("Device report: unknown, unknown", link.title)
    }

    @Test
    fun `RAM comes from the report first, else the device, rounded to the size on the box`() {
        assertEquals("AYN Thor, 12 GB", DeviceReportBuilder.deviceLine("x", DeviceFacts("AYN", "Thor", 11_600_000), STRINGS))
        assertEquals("AYN Thor, 16 GB", DeviceReportBuilder.deviceLine(REPORT, DeviceFacts("AYN", "Thor", 7_000_000), STRINGS))
        assertEquals("AYN Thor", DeviceReportBuilder.deviceLine("x", DeviceFacts("AYN", "Thor", null), STRINGS))
        assertEquals(8, DeviceReportBuilder.marketedGb(7_600_000))
        assertEquals(40, DeviceReportBuilder.marketedGb(40L * 1024 * 1024 - 1))
    }

    @Test
    fun `a model that already names the maker isn't doubled`() {
        assertEquals("AYN Thor", DeviceReportBuilder.deviceLine("x", DeviceFacts("AYN", "AYN Thor", null), STRINGS))
    }

    @Test
    fun `package line reads Basic, auto, and leaves out what the report doesn't say`() {
        val basic = "last start: basic\ninstalled: VERSION=8.9 TUNING=auto"
        assertEquals("auto zip, Basic, version 8.9", DeviceReportBuilder.packageLine(basic, STRINGS))
        assertEquals("Plus", DeviceReportBuilder.packageLine("last start: plus\ninstalled:  ", STRINGS))
    }

    /** The query parameters of [url], decoded. */
    private fun query(url: String): Map<String, String> =
        url.substringAfter('?').split('&').associate { part ->
            val (key, value) = part.split('=', limit = 2)
            key to URLDecoder.decode(value, UTF_8)
        }

    private companion object {
        val STRINGS = DeviceReportStrings(
            title = "Device report: %1\$s, %2\$s",
            headingDevice = "**Device**",
            headingPackage = "**Package**",
            headingHow = "**How it went**",
            headingReport = "**Report file**",
            howPrompt = "(How it went?)",
            ramGb = "%1\$d GB",
            packageZip = "%1\$s zip",
            packageVersion = "version %1\$s",
            modePlus = "Plus",
            modeBasic = "Basic",
            unknown = "unknown",
            trimmedNote = "TRIMMED NOTE",
            trimmedEnd = "TRIMMED END",
        )

        val REPORT = """
            AYNRAMSCRIPT report, 2026-12-11 10:00:00

            == state
            running (pid 710)
            last start: plus
            autostart: off
            installed: VERSION=8.9 TUNING=16gb

            == device
            ro.product.manufacturer=AYN
            ro.product.model=Thor

            == memory
            MemTotal:       15500028 kB
            MemFree:          246900 kB
        """.trimIndent() + "\n"

        val ODIN_REPORT = REPORT.replace("manufacturer=AYN", "manufacturer=ayn").replace("model=Thor", "model=Odin3")
    }
}
