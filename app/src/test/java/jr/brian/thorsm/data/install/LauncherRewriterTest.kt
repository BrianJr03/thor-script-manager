package jr.brian.thorsm.data.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class LauncherRewriterTest {
    private val target = "/sdcard/Download/AynRamScript/8.3-16gb/dropcache_ctl.sh"

    @Test
    fun `rewrites only the path`() {
        val original = "# AYNRAMSCRIPT: start plus (cache control and parked RAM switched on). Recommended.\n" +
            "sh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh start plus > /dev/null 2>&1 &\n"
        assertEquals(
            "# AYNRAMSCRIPT: start plus (cache control and parked RAM switched on). Recommended.\n" +
                "sh $target start plus > /dev/null 2>&1 &\n",
            LauncherRewriter.rewrite(original, target),
        )
    }

    @Test
    fun `strips crlf`() {
        val out = LauncherRewriter.rewrite("# x\r\nsh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh stop > /dev/null 2>&1 &\r\n", target)!!
        assertFalse(out.contains('\r'))
        assertEquals("# x\nsh $target stop > /dev/null 2>&1 &\n", out)
    }

    @Test
    fun `rewriting twice is stable`() {
        val once = LauncherRewriter.rewrite("sh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh report > /dev/null 2>&1 &", target)!!
        assertEquals(once, LauncherRewriter.rewrite(once, target))
    }

    @Test
    fun `comment mentioning the file is left alone`() {
        assertNull(LauncherRewriter.rewrite("# runs dropcache_ctl.sh\necho hi\n", target))
    }
}
