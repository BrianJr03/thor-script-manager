package jr.brian.thorsm.data.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageNamesTest {
    private val names = mapOf(
        "app.gamenative" to "GameNative",
        "com.droiddeck.launcher" to "DroidDeck",
        "dev.eden.eden_emulator.nightly" to "Eden Nightly",
        "com.foo" to "Foo",
    )

    private fun named(text: String, names: Map<String, String> = this.names) = PackageNames.withAppNames(text, names, SEPARATOR)

    @Test
    fun `the watched apps in AynRamScript's status line show by name`() {
        val status = "running (pid 18342), plus. Watching app.gamenative com.droiddeck.launcher dev.bananative.android " +
            "dev.eden.eden_emulator.nightly"
        assertEquals(
            "running (pid 18342), plus. Watching GameNative, DroidDeck, dev.bananative.android, Eden Nightly",
            named(status),
        )
    }

    @Test
    fun `text without packages is unchanged`() {
        listOf("", "stopped", "running (pid 28149), plus", "window closed, nothing started or changed").forEach {
            assertEquals(it, named(it))
        }
    }

    @Test
    fun `packages that aren't installed stay as they are`() {
        assertEquals("Watching org.ppsspp.ppsspp", named("Watching org.ppsspp.ppsspp"))
        assertEquals("Watching org.ppsspp.ppsspp com.retroarch", named("Watching org.ppsspp.ppsspp com.retroarch"))
    }

    @Test
    fun `no names leaves the text as it is`() {
        val status = "Watching app.gamenative com.droiddeck.launcher"
        assertEquals(status, named(status, emptyMap()))
    }

    @Test
    fun `a blank name keeps the package`() {
        assertEquals("Watching app.gamenative", named("Watching app.gamenative", mapOf("app.gamenative" to " ")))
    }

    @Test
    fun `punctuation around a package stays`() {
        assertEquals("Watching DroidDeck, autostart on", named("Watching com.droiddeck.launcher, autostart on"))
        assertEquals("Watching DroidDeck.", named("Watching com.droiddeck.launcher."))
        assertEquals("(DroidDeck), then GameNative;", named("(com.droiddeck.launcher), then app.gamenative;"))
        assertEquals("\"DroidDeck\" and [GameNative]!", named("\"com.droiddeck.launcher\" and [app.gamenative]!"))
        assertEquals("GameNative,DroidDeck", named("app.gamenative,com.droiddeck.launcher"))
    }

    @Test
    fun `a list already split by commas gets no extra separator`() {
        assertEquals("Watching GameNative, DroidDeck", named("Watching app.gamenative, com.droiddeck.launcher"))
    }

    @Test
    fun `part of a longer token is left alone`() {
        listOf(
            "/data/data/com.droiddeck.launcher",
            "com.droiddeck.launcher/base.apk",
            "com.droiddeck.launcher:remote",
            "com.droiddeck.launcher.1",
            "com.droiddeck.launcherx",
            "xapp.gamenative",
            "pkg=app.gamenative",
            "com.foo.bar",
        ).forEach { assertEquals(it, named(it)) }
    }

    @Test
    fun `the longest package wins over one it starts with`() {
        assertEquals("com.foo.bar and Foo", named("com.foo.bar and com.foo"))
    }

    @Test
    fun `every copy of a package is replaced`() {
        assertEquals("GameNative (GameNative) GameNative.", named("app.gamenative (app.gamenative) app.gamenative."))
    }

    @Test
    fun `a name is put in as written`() {
        assertEquals("Watching $1 \\0 app", named("Watching app.gamenative", mapOf("app.gamenative" to "$1 \\0 app")))
    }

    @Test
    fun `finds each package once and nothing else`() {
        val found = PackageNames.findIn(
            "running (pid 18342), plus. Watching app.gamenative com.droiddeck.launcher, app.gamenative 8.6-auto v0.1.0 " +
                "/sdcard/Download/AynRamScript/dropcache.conf e.g.",
        )
        assertEquals(setOf("app.gamenative", "com.droiddeck.launcher", "e.g"), found)
    }

    @Test
    fun `finds nothing in plain text`() {
        assertTrue(PackageNames.findIn("stopped (pid 1). Autostart on, 3 apps").isEmpty())
    }

    private companion object {
        const val SEPARATOR = ", "
    }
}
