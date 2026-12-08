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
}
