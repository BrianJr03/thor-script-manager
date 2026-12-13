package jr.brian.thorsm.data.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** savescript_apps.txt: the lines `applist` writes, and what else a file on shared storage could hold. */
class AppListParserTest {
    private fun line(vararg fields: String) = fields.joinToString("\t")

    @Test
    fun `reads SaveScript's APPS and APP lines`() {
        val text = listOf(
            line("APPS", "1796872904", "0.1.8"),
            line("APP", "app.gamenative", "10231", "52", "0.6.1 beta", "com.android.vending", "190000000", "20000000000", "300000000", "split"),
            line("APP", "jr.brian.thorsm", "10400", "1902", "1.9.2", "-", "9000000", "3000000", "1000000", "thorsm,debuggable"),
            line("APP", "com.example.shared", "10300", "3", "1.0", "-", "4000", "2000", "0", "shared_uid"),
            line("APP", "org.ppsspp.ppsspp", "-", "-", "-", "-", "-", "-", "-", "-"),
        ).joinToString("\r\n") + "\r\n"
        val list = AppListParser.parse(text)!!
        assertEquals(1_796_872_904L, list.time)
        assertEquals("0.1.8", list.version)
        assertEquals(emptyList<Any>(), list.skipped)
        assertEquals(listOf("app.gamenative", "jr.brian.thorsm", "com.example.shared", "org.ppsspp.ppsspp"), list.apps.map { it.packageName })
        val gameNative = list.apps[0]
        assertEquals(
            InstalledApp(
                "app.gamenative", 10_231, 52, "0.6.1 beta", "com.android.vending", 190_000_000, 20_000_000_000, 300_000_000,
                setOf(AppFlag.SPLIT),
            ),
            gameNative,
        )
        assertTrue(gameNative.canBackUp)
        // APK and data; the estimate leaves the cache out.
        assertEquals(20_190_000_000, gameNative.bytes)
        assertEquals(19_890_000_000, gameNative.backupEstimate)
        assertEquals(AppBlock.THORSM, list.apps[1].block)
        assertEquals(setOf(AppFlag.THORSM, AppFlag.DEBUGGABLE), list.apps[1].flags)
        assertEquals(AppBlock.SHARED_UID, list.apps[2].block)
        assertFalse(list.apps[2].canBackUp)
        // Everything unknown: nulls, no flags, size 0.
        assertEquals(InstalledApp("org.ppsspp.ppsspp"), list.apps[3])
        assertEquals(0L, list.apps[3].bytes)
    }

    @Test
    fun `fields added at the end, unknown flags and unknown records are ignored`() {
        val text = listOf(
            line("APPS", "1", "0.2.0", "more"),
            line("NOTE", "something new"),
            line("APP", "a.b", "1", "2", "v", "-", "10", "20", "5", "split,newflag", "extra", "fields"),
        ).joinToString("\n")
        val list = AppListParser.parse(text)!!
        assertEquals(listOf(InstalledApp("a.b", 1, 2, "v", null, 10, 20, 5, setOf(AppFlag.SPLIT))), list.apps)
        assertEquals(emptyList<Any>(), list.skipped)
    }

    @Test
    fun `lines that don't fit are skipped, and so is a second line for an app`() {
        val text = listOf(
            line("APPS", "1", "0.1.8"),
            line("APP", "a.b", "1", "2", "v", "-", "10", "20", "5"),
            line("APP", "../evil", "1", "2", "v", "-", "10", "20", "5", "-"),
            line("APP", "c.d", "x", "2", "v", "-", "10", "20", "5", "-"),
            line("APP", "e.f", "1", "2", "v", "-", "-10", "20", "5", "-"),
            line("APP", "g.h", "1", "2", "v", "-", "10", "20", "5", "-"),
            line("APP", "g.h", "1", "2", "v", "-", "10", "20", "5", "-"),
        ).joinToString("\n")
        val list = AppListParser.parse(text)!!
        assertEquals(listOf("g.h"), list.apps.map { it.packageName })
        assertEquals(listOf(2, 3, 4, 5, 7), list.skipped.map { it.number })
    }

    @Test
    fun `an installer that isn't a package and a version name with control characters are cleaned`() {
        val text = listOf(
            line("APPS", "1", "0.1.8"),
            line("APP", "a.b", "1", "2", "1.0\u0007", "not a package", "10", "20", "5", "-"),
        ).joinToString("\n")
        val app = AppListParser.parse(text)!!.apps.single()
        assertEquals("1.0", app.versionName)
        assertNull(app.installer)
    }

    @Test
    fun `without an APPS line there is no list`() {
        assertNull(AppListParser.parse(""))
        assertNull(AppListParser.parse(line("APP", "a.b", "1", "2", "v", "-", "10", "20", "5", "-")))
        assertNull(AppListParser.parse("APPS\t1\n"))
    }

    @Test
    fun `package names are checked the way SaveScript checks them`() {
        listOf("a", "a.b", "com.example_app.x1").forEach { assertTrue(it, AppNames.isValidPackage(it)) }
        listOf("", ".a", "a.", "a..b", "a/b", "a b", "a;b", "-a").forEach { assertFalse(it, AppNames.isValidPackage(it)) }
    }
}
