package jr.brian.thorsm.data.conf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfEditorTest {
    private val example = """
        # Run dropcache_apps.sh to get the package names of the apps on this
        # device.
        #APPS=com.droiddeck.launcher,com.example.other

        #HIGH_MB=2560
    """.trimIndent() + "\n"

    @Test
    fun `example has no active apps line`() {
        assertNull(ConfEditor.apps(example))
    }

    @Test
    fun `fills the commented line of the example`() {
        val out = ConfEditor.withApps(example, listOf("com.droiddeck.launcher", "org.ppsspp.ppsspp"))
        assertEquals(listOf("com.droiddeck.launcher", "org.ppsspp.ppsspp"), ConfEditor.apps(out))
        assertTrue(out.contains("#HIGH_MB=2560"))
        assertTrue(out.contains("# Run dropcache_apps.sh"))
        assertEquals(example.lines().size, out.lines().size)
    }

    @Test
    fun `replaces the active line and drops duplicates`() {
        val conf = "APPS=a.b\nHIGH_MB=2000\nAPPS=c.d\n"
        assertEquals("APPS=x.y\nHIGH_MB=2000\n", ConfEditor.withApps(conf, listOf("x.y")))
    }

    @Test
    fun `appends when there is no apps line`() {
        assertEquals("HIGH_MB=2000\nAPPS=x.y\n", ConfEditor.withApps("HIGH_MB=2000\n", listOf("x.y")))
    }

    @Test
    fun `empty list comments the line out`() {
        val out = ConfEditor.withApps("APPS=a.b\n", emptyList())
        assertNull(ConfEditor.apps(out))
    }

    @Test
    fun `strips characters the script would drop`() {
        assertEquals(listOf("a.brm", "c.d"), ConfEditor.apps(ConfEditor.withApps("", listOf("a.b;rm", " c.d "))))
    }

    @Test
    fun `value reads a key the way conf_get does`() {
        assertEquals("a,b", ConfEditor.value("KEY=a,b\n", "KEY"))
        assertEquals("a b", ConfEditor.value("KEY=\"a b\" # note\n", "KEY"))
        assertEquals("a # not a comment", ConfEditor.value("KEY='a # not a comment'\n", "KEY"))
        assertEquals("a", ConfEditor.value("  KEY = a   # note\n", "KEY"))
        assertEquals("a#b", ConfEditor.value("KEY=a#b\n", "KEY"))
        assertEquals("", ConfEditor.value("KEY=# all\n", "KEY"))
        assertEquals("", ConfEditor.value("KEY=\n", "KEY"))
        assertEquals("b", ConfEditor.value("KEY=a\r\nKEY=b\r\n", "KEY"))
        assertNull(ConfEditor.value("#KEY=a\nKEYS=b\nOTHER_KEY=c\n", "KEY"))
    }

    @Test
    fun `withValue changes only the line the script reads`() {
        val conf = "# keep\nKEY=old\nA=1\n  KEY=last   # mine\nB=2\n"
        assertEquals("# keep\nKEY=old\nA=1\n  KEY=new   # mine\nB=2\n", ConfEditor.withValue(conf, "KEY", "new"))
        assertEquals("KEY=new # all\n", ConfEditor.withValue("KEY= # all\n", "KEY", "new"))
        assertEquals("KEY=new # q\n", ConfEditor.withValue("KEY=\"a b\" # q\n", "KEY", "new"))
    }

    @Test
    fun `withValue keeps CRLF line endings and every other byte`() {
        val conf = "# one\r\nKEY=a\r\nEMU_x=\"com.x|-|-\"\r\n"
        assertEquals("# one\r\nKEY=b\r\nEMU_x=\"com.x|-|-\"\r\n", ConfEditor.withValue(conf, "KEY", "b"))
        assertEquals("A=1\r\nKEY=b\r\n", ConfEditor.withValue("A=1\r\n", "KEY", "b"))
    }

    @Test
    fun `withValue fills a commented line, else adds one at the end`() {
        assertEquals("# about\nKEY=b\nA=1\n", ConfEditor.withValue("# about\n#KEY=a\nA=1\n", "KEY", "b"))
        assertEquals("A=1\nKEY=b\n", ConfEditor.withValue("A=1\n", "KEY", "b"))
        assertEquals("A=1\nKEY=b\n", ConfEditor.withValue("A=1", "KEY", "b"))
        assertEquals("KEY=b\n", ConfEditor.withValue("", "KEY", "b"))
    }
}
