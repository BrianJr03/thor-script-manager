package jr.brian.thorsm.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ShellSafeTest {
    @Test
    fun `real tags, folders and asset names are safe`() {
        listOf("8.3", "8.4-16gb", "v1.2.0", "AYNRAMSCRIPT", "AynRamScript-8.0-16gb.zip", "thorsm_1.3.0.apk").forEach {
            assertTrue(it, ShellSafe.isSafeName(it))
        }
    }

    @Test
    fun `names that could leave a folder or change a command are not safe`() {
        listOf(
            "", ".", "..", "../x", "a/b", "a\\b", "8.3'; reboot; '", "$(reboot)", "`reboot`", "a;b", "a b", "a\nb",
            "a&b", "a|b", "a>b", "*", "~", "-rf", "-", "8.3\u0000", "ü",
        ).forEach { assertFalse(it, ShellSafe.isSafeName(it)) }
    }

    @Test
    fun `plain NAME=value words are safe assignments`() {
        listOf("AYNRAM_NEWEST=1", "_X=a.b-c", "A1=v").forEach { assertTrue(it, ShellSafe.isSafeAssignment(it)) }
        listOf(
            "", "AYNRAM_NEWEST", "AYNRAM_NEWEST=", "=1", "1A=1", "lower=1", "A=1 B=2", "A=1;reboot", "A=\$(id)",
            "A='1'", "A=1\n", "A=`id`",
        ).forEach { assertFalse(it, ShellSafe.isSafeAssignment(it)) }
    }

    @Test
    fun `quote wraps in single quotes and escapes them`() {
        assertEquals("'abc'", ShellSafe.quote("abc"))
        assertEquals("''", ShellSafe.quote(""))
        assertEquals("'it'\\''s'", ShellSafe.quote("it's"))
    }

    @Test
    fun `a quoted value reaches sh as one unchanged word`() {
        val sh = File("/bin/sh")
        if (!sh.canExecute()) return
        listOf("plain", "it's", "'; touch /tmp/x; '", "$(id)", "`id`", "a b\tc", "\$HOME", "a\nb", "\\'", "''").forEach {
            val process = ProcessBuilder(sh.path, "-c", "printf '%s|' ${ShellSafe.quote(it)}").start()
            val out = process.inputStream.bufferedReader().readText()
            process.waitFor()
            assertEquals(it, "$it|", out)
        }
    }
}
