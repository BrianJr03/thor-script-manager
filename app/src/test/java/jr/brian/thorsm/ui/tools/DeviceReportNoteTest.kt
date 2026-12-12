package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.R
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceReportNoteTest {
    @Test
    fun `a whole report that was copied says it is on the clipboard to paste if needed`() {
        assertEquals(R.string.device_report_opened, deviceReportNote(copied = true, trimmed = false))
    }

    @Test
    fun `a trimmed report that was copied says to paste the full one`() {
        assertEquals(R.string.device_report_opened_clipboard, deviceReportNote(copied = true, trimmed = true))
    }

    @Test
    fun `a failed copy says so, trimmed or not`() {
        assertEquals(R.string.device_report_clipboard_failed, deviceReportNote(copied = false, trimmed = false))
        assertEquals(R.string.device_report_clipboard_failed, deviceReportNote(copied = false, trimmed = true))
    }
}
