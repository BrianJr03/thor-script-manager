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
    fun `the mode of 8_5 and 8_6 lines, with and without the watched apps`() {
        val lines = mapOf(
            // 8.5 and 8.6 after their own window: the watched apps and autostart follow the mode.
            "running (pid 13679), plus. Watching app.gamenative com.droiddeck.launcher dev.bananative.android " +
                "dev.eden.eden_emulator.nightly dev.nxnative.android.peanuts gamehub.lite xendroid.compose " +
                "xendroid.compose.fork xyz.aethersx2.android, autostart on" to "plus",
            "running (pid 18342), basic. Watching app.gamenative com.droiddeck.launcher, autostart off" to "basic",
            // Started without the window (a boot start, Run script as Root on a device without it).
            "running (pid 18342), plus" to "plus",
            "running (pid 18342), basic" to "basic",
            // An empty watch list.
            "running (pid 18342), basic. Watching , autostart on" to "basic",
        )
        lines.forEach { (state, mode) ->
            val status = StatusFile.parse("AYNRAMSCRIPT\n2026-12-09 16:28:37  $state\nautostart: on\n")!!
            assertEquals(state, mode, status.mode)
        }
    }

    @Test
    fun `lines that aren't a start have no mode`() {
        listOf(
            "running (pid 4242)",
            "not running",
            "stopped (pid 18342)",
            "report written to /sdcard/Download/AYNRAMSCRIPT/8.6-auto/dropcache_report.txt",
            "window closed, nothing started or changed",
            // 8.8: "Still running" after the menu is not a start, so the mode comes from dropcache.mode.
            "menu closed, nothing changed. Still running (pid 4242), plus. Watching com.droiddeck.launcher, autostart off",
            "menu closed, nothing changed. Not running: press Start to start it.",
            "stopped. Tap the notification to start again.",
            "the menu could not open, nothing changed",
            "start failed: the running copy (pid 18342) did not stop. Reboot and try again.",
        ).forEach { state -> assertNull(state, StatusFile(null, state, null, "").mode) }
    }

    @Test
    fun `parses an 8_8 standby status`() {
        val status = StatusFile.parse(
            "AYNRAMSCRIPT\n2026-12-10 10:02:00  stopped. Tap the notification to start again.\nautostart: off\n\n" +
                "Last lines of the log:\n12-10 10:02:00 stopped (pid 4242)\n",
        )!!
        assertEquals(LocalDateTime.of(2026, 12, 10, 10, 2), status.time)
        assertFalse(status.isRunningState)
        assertEquals("stopped. Tap the notification to start again.", status.state)
        assertEquals(false, status.autostart)
        assertEquals("12-10 10:02:00 stopped (pid 4242)", status.logTail)
    }

    @Test
    fun `garbage is null`() {
        assertNull(StatusFile.parse("hello"))
        assertNull(StatusFile.parse(""))
    }
}
