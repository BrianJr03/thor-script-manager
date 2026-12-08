package jr.brian.thorsm.data.conf

import org.junit.Assert.assertEquals
import org.junit.Test

class AppsListParserTest {
    @Test
    fun `reads the indented package list`() {
        val text = """
            AYNRAMSCRIPT apps, 2026-12-07 11:00:00

            To have the script watch apps other than DroidDeck: copy dropcache.conf.example
            line, separated by commas, then start again with dropcache_run_plus.sh. For example:

            APPS=com.droiddeck.launcher,another.package.name

            The apps you installed, by package name:
              com.droiddeck.launcher
              org.ppsspp.ppsspp
              com.retroarch
        """.trimIndent()
        assertEquals(listOf("com.droiddeck.launcher", "org.ppsspp.ppsspp", "com.retroarch"), AppsListParser.parse(text))
    }

    @Test
    fun `no header is empty`() {
        assertEquals(emptyList<String>(), AppsListParser.parse("nothing here"))
    }
}
