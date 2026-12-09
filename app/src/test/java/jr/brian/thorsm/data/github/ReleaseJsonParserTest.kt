package jr.brian.thorsm.data.github

import jr.brian.thorsm.data.script.ScriptPackage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ReleaseJsonParserTest {
    private val json = """
        [
          {"tag_name":"8.3","name":"8.3","draft":false,"prerelease":false,"published_at":"2026-12-07T10:18:19Z",
           "body":"Line one\r\nLine two",
           "assets":[
             {"name":"AynRamScript-16gb.zip","browser_download_url":"https://x/16.zip","size":100},
             {"name":"AynRamScript-auto.zip","browser_download_url":"https://x/auto.zip","size":101},
             {"name":"notes.txt","browser_download_url":"https://x/n","size":1}
           ]},
          {"tag_name":"8.0","name":"","draft":false,"prerelease":false,"published_at":"2026-12-01T23:38:50Z","body":"",
           "assets":[{"name":"AynRamScript-8.0-12gb.zip","browser_download_url":"https://x/80.zip","size":5}]},
          {"tag_name":"9.0","draft":true,"assets":[]}
        ]
    """.trimIndent()

    @Test
    fun `parses releases and maps assets to packages`() {
        val releases = ReleaseJsonParser.parse(json)
        assertEquals(listOf("8.3", "8.0"), releases.map { it.tag })
        val r = releases[0]
        assertEquals(Instant.parse("2026-12-07T10:18:19Z"), r.publishedAt)
        assertEquals("Line one\nLine two", r.notes)
        assertEquals(setOf(ScriptPackage.GB16, ScriptPackage.AUTO), r.assets.keys)
        assertEquals("https://x/16.zip", r.assets[ScriptPackage.GB16]?.url)
        assertEquals("8.0", releases[1].name)
        assertEquals(setOf(ScriptPackage.GB12), releases[1].assets.keys)
    }

    @Test
    fun `asset names`() {
        assertEquals(ScriptPackage.GB8, ReleaseJsonParser.packageOf("AynRamScript-8.0-8gb.zip"))
        assertNull(ReleaseJsonParser.packageOf("AynRamScript-16gb.tar"))
        assertNull(ReleaseJsonParser.packageOf("source.zip"))
    }

    @Test
    fun `releases with unsafe tags and assets with unsafe names are skipped`() {
        val skipped = mutableListOf<String>()
        val releases = ReleaseJsonParser.parse(
            """
            [
              {"tag_name":"8.3'; reboot; '","assets":[{"name":"AynRamScript-16gb.zip","browser_download_url":"u"}]},
              {"tag_name":"../../x","assets":[]},
              {"tag_name":"$(id)","assets":[]},
              {"tag_name":"..","assets":[]},
              {"tag_name":"8.4","assets":[
                {"name":"AynRamScript-16gb.zip","browser_download_url":"https://x/16.zip","size":1},
                {"name":"../AynRamScript-8gb.zip","browser_download_url":"https://x/8.zip","size":1},
                {"name":"a b-12gb.zip","browser_download_url":"https://x/12.zip","size":1}
              ]}
            ]
            """.trimIndent(),
        ) { skipped += it }
        assertEquals(listOf("8.4"), releases.map { it.tag })
        assertEquals(setOf(ScriptPackage.GB16), releases.single().assets.keys)
        assertEquals(6, skipped.size)
        assertTrue(skipped.any { it.contains("reboot") })
    }
}
