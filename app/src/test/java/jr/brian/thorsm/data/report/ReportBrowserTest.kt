package jr.brian.thorsm.data.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportBrowserTest {
    private val browsers = listOf("org.mozilla.firefox", "com.android.chrome")

    @Test
    fun `the default browser wins when one is set`() {
        assertEquals("com.android.chrome", ReportBrowser.choose("com.android.chrome", browsers))
    }

    @Test
    fun `the system chooser as default falls back to the first browser`() {
        assertEquals("org.mozilla.firefox", ReportBrowser.choose("android", browsers))
    }

    @Test
    fun `no default falls back to the first browser`() {
        assertEquals("org.mozilla.firefox", ReportBrowser.choose(null, browsers))
    }

    @Test
    fun `no browser leaves it to the system`() {
        assertNull(ReportBrowser.choose(null, emptyList()))
        assertNull(ReportBrowser.choose("android", emptyList()))
    }
}
