package jr.brian.thorsm.data.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherRewriterTest {
    private val target = "/sdcard/Download/AynRamScript/8.3-16gb/dropcache_ctl.sh"
    private val find86 = "\"\$(find /sdcard/Download/ /sdcard/ -maxdepth 3 -name dropcache_ctl.sh 2>/dev/null | head -n 1)\""

    @Test
    fun `rewrites only the path`() {
        val original = "# AYNRAMSCRIPT: start plus (cache control and parked RAM switched on). Recommended.\n" +
            "sh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh start plus > /dev/null 2>&1 &\n"
        assertEquals(
            "# AYNRAMSCRIPT: start plus (cache control and parked RAM switched on). Recommended.\n" +
                "sh '$target' start plus > /dev/null 2>&1 &\n",
            LauncherRewriter.rewrite(original, target),
        )
    }

    @Test
    fun `replaces the whole 8_6 find lookup, not the name inside it`() {
        val original = "# AYNRAMSCRIPT: stop.\nsh $find86 stop > /dev/null 2>&1 &\n"
        assertEquals("# AYNRAMSCRIPT: stop.\nsh '$target' stop > /dev/null 2>&1 &\n", LauncherRewriter.rewrite(original, target))
    }

    @Test
    fun `strips crlf`() {
        val out = LauncherRewriter.rewrite("# x\r\nsh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh stop > /dev/null 2>&1 &\r\n", target)!!
        assertFalse(out.contains('\r'))
        assertEquals("# x\nsh '$target' stop > /dev/null 2>&1 &\n", out)
    }

    @Test
    fun `rewriting twice is stable`() {
        val once = LauncherRewriter.rewrite("sh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh report > /dev/null 2>&1 &", target)!!
        assertEquals(once, LauncherRewriter.rewrite(once, target))
        val once86 = LauncherRewriter.rewrite("sh $find86 report > /dev/null 2>&1 &", target)!!
        assertEquals(once86, LauncherRewriter.rewrite(once86, target))
    }

    @Test
    fun `a path with a quote stays one word`() {
        assertEquals("sh '/a/it'\\''s/dropcache_ctl.sh' stop", LauncherRewriter.rewrite("sh dropcache_ctl.sh stop", "/a/it's/dropcache_ctl.sh"))
    }

    @Test
    fun `comment mentioning the file is left alone`() {
        assertNull(LauncherRewriter.rewrite("# runs dropcache_ctl.sh\necho hi\n", target))
        assertNull(LauncherRewriter.rewrite("# sh $find86 start\n", target))
    }

    @Test
    fun `settings go in front of sh, for both launcher forms`() {
        val env = listOf("AYNRAM_NEWEST=1")
        assertEquals(
            "# x\nAYNRAM_NEWEST=1 sh '$target' start plus > /dev/null 2>&1 &\n",
            LauncherRewriter.rewrite("# x\nsh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh start plus > /dev/null 2>&1 &\n", target, env = env),
        )
        assertEquals(
            "# x\nAYNRAM_NEWEST=1 sh '$target' start > /dev/null 2>&1 &\n",
            LauncherRewriter.rewrite("# x\nsh $find86 start > /dev/null 2>&1 &\n", target, env = env),
        )
    }

    @Test
    fun `rewriting twice with settings is stable`() {
        val env = listOf("AYNRAM_NEWEST=1")
        listOf(
            "sh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh start plus > /dev/null 2>&1 &",
            "sh $find86 start > /dev/null 2>&1 &",
        ).forEach { original ->
            val once = LauncherRewriter.rewrite(original, target, env = env)!!
            assertEquals(once, LauncherRewriter.rewrite(once, target, env = env))
            assertEquals(1, Regex("AYNRAM_NEWEST").findAll(once).count())
        }
    }

    @Test
    fun `a setting of the same name is replaced, others are kept`() {
        assertEquals(
            "FOO=bar AYNRAM_NEWEST=1 sh '$target' start",
            LauncherRewriter.rewrite("AYNRAM_NEWEST=0 FOO=bar sh dropcache_ctl.sh start", target, env = listOf("AYNRAM_NEWEST=1")),
        )
        assertEquals("FOO=bar sh '$target' stop", LauncherRewriter.rewrite("FOO=bar sh dropcache_ctl.sh stop", target))
    }

    @Test
    fun `an unsafe setting is refused`() {
        listOf("A=1; reboot", "a=1", "A=", "=1", "A=\$(id)").forEach { setting ->
            assertTrue(setting, runCatching { LauncherRewriter.rewrite("sh dropcache_ctl.sh start", target, env = listOf(setting)) }.isFailure)
        }
    }

    @Test
    fun `sh running another script is left alone`() {
        assertNull(LauncherRewriter.rewrite("sh /sdcard/other.sh dropcache_ctl.sh\n", target))
    }
}
