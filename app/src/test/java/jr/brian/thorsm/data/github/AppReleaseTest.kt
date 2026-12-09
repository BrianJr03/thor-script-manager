package jr.brian.thorsm.data.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReleaseTest {
    @Test
    fun `newer versions`() {
        assertTrue(AppVersion.isNewer("1.0.1", "1.0.0"))
        assertTrue(AppVersion.isNewer("1.10.0", "1.9.9"))
        assertTrue(AppVersion.isNewer("v2.0", "1.9.9"))
        assertTrue(AppVersion.isNewer("1.0.0.1", "1.0.0"))
    }

    @Test
    fun `same or older is not newer`() {
        assertFalse(AppVersion.isNewer("1.0.0", "1.0.0"))
        assertFalse(AppVersion.isNewer("1.0.0", "1.0.0-debug"))
        assertFalse(AppVersion.isNewer("0.9.9", "1.0.0"))
        assertFalse(AppVersion.isNewer("1.0", "1.0.0"))
    }

    @Test
    fun `parses the latest release and its apk`() {
        val release = AppReleaseParser.parse(
            """
            {"tag_name":"v1.1.0","body":"Line one\r\nLine two","assets":[
              {"name":"notes.txt","browser_download_url":"https://x/n","size":1},
              {"name":"thor-script-manager-1.1.0.apk","browser_download_url":"https://x/app.apk","size":2522019}
            ]}
            """.trimIndent(),
        )
        assertEquals("v1.1.0", release.tag)
        assertEquals("1.1.0", release.version)
        assertEquals("Line one\nLine two", release.notes)
        assertEquals("thor-script-manager-1.1.0.apk", release.apkName)
        assertEquals("https://x/app.apk", release.apkUrl)
        assertEquals(2522019L, release.apkSize)
    }

    @Test(expected = IllegalStateException::class)
    fun `a release without an apk is refused`() {
        AppReleaseParser.parse("""{"tag_name":"v1.1.0","assets":[]}""")
    }

    @Test
    fun `an apk with an unsafe name is not picked`() {
        val release = AppReleaseParser.parse(
            """
            {"tag_name":"v1.1.0","assets":[
              {"name":"x'; reboot; '.apk","browser_download_url":"https://x/bad.apk","size":1},
              {"name":"thorsm-1.1.0.apk","browser_download_url":"https://x/app.apk","size":2}
            ]}
            """.trimIndent(),
        )
        assertEquals("thorsm-1.1.0.apk", release.apkName)
    }

    @Test(expected = IllegalStateException::class)
    fun `a release whose only apk has an unsafe name is refused`() {
        AppReleaseParser.parse(
            """{"tag_name":"v1.1.0","assets":[{"name":"../x.apk","browser_download_url":"u","size":1}]}""",
        )
    }
}
