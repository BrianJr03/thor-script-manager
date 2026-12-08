package jr.brian.thorsm.data.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class StatusFileTest {
    private val running = """
        AYNRAMSCRIPT
        2026-12-07 11:04:43  running (pid 28149), plus
        autostart: off

        This file is rewritten every time one of the files in this folder is run. After a
        reboot the script is not running, unless autostart is on.

        Last lines of the log:
        12-07 11:04:41 stopped (pid 14808)
        12-07 11:04:41 start v8.3 16gb plus=1 zone=normal restore=1 uid=0 pid=28149
    """.trimIndent()

    @Test
    fun `parses a running status`() {
        val status = StatusFile.parse(running)!!
        assertEquals(LocalDateTime.of(2026, 12, 7, 11, 4, 43), status.time)
        assertTrue(status.isRunningState)
        assertEquals("plus", status.mode)
        assertEquals(false, status.autostart)
        assertTrue(status.logTail.startsWith("12-07 11:04:41 stopped"))
        assertTrue(status.logTail.endsWith("pid=28149"))
    }

    @Test
    fun `stopped status has no mode`() {
        val status = StatusFile.parse("AYNRAMSCRIPT\r\n2026-12-07 12:00:00  stopped\r\nautostart: on\r\n")!!
        assertFalse(status.isRunningState)
        assertNull(status.mode)
        assertEquals(true, status.autostart)
        assertEquals("stopped", status.state)
    }

    @Test
    fun `garbage is null`() {
        assertNull(StatusFile.parse("hello"))
        assertNull(StatusFile.parse(""))
    }
}
