package jr.brian.thorsm.data.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun `sh running another script is left alone`() {
        assertNull(LauncherRewriter.rewrite("sh /sdcard/other.sh dropcache_ctl.sh\n", target))
    }
}
