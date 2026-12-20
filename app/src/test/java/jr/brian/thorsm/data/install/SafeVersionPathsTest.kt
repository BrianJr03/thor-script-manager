package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.github.ReleaseJsonParser
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.domain.InstalledVersion
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SafeVersionPathsTest {
    private val root = File("/sdcard/Download/AynRamScript")

    @Test
    fun `the shell line for a version folder is unchanged for real names`() {
        val shell = VersionFolders.shellPath("AynRamScript", "8.4-16gb")
        assertEquals("/sdcard/Download/AynRamScript/8.4-16gb", shell)
        assertEquals(
            "AYNRAM_NEWEST=1 sh '/sdcard/Download/AynRamScript/8.4-16gb/dropcache_ctl.sh' start plus",
            CommandLines.shellLine(AynRamScriptProfile, AynRamScriptCommands.START_PLUS, shell),
        )
        assertEquals("/sdcard/Download/AYNRAMSCRIPT", VersionFolders.shellPath("AYNRAMSCRIPT", VersionFolders.LEGACY_FOLDER))
    }

    @Test
    fun `unsafe folder names never become a shell path`() {
        listOf("8.3'; reboot; '-16gb", "../../data-16gb", "..", "$(id)-auto", "a b-8gb", "").forEach { name ->
            val thrown = runCatching { VersionFolders.shellPath("AynRamScript", name) }.exceptionOrNull()
            assertTrue(name, thrown is IllegalArgumentException)
        }
        assertTrue(runCatching { VersionFolders.shellPath("x'y", "8.4-16gb") }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `a malicious release never produces a command or path outside the version root`() {
        val tags = listOf(
            "8.3'; reboot; '", "../../../data/local/tmp", "..", ".", "$(reboot)", "`reboot`", "a/b", "8.3\nreboot",
            "8.3;reboot", "-rf", "8.4",
        )
        val json = tags.joinToString(",", "[", "]") { tag ->
            """{"tag_name":${JSONObject.quote(tag)},"assets":[{"name":"AynRamScript-16gb.zip","browser_download_url":"u"}]}"""
        }
        val releases = ReleaseJsonParser.parse(json)
        assertEquals(listOf("8.4"), releases.map { it.tag })
        releases.forEach { release ->
            ScriptPackage.entries.forEach { pkg ->
                val name = InstalledVersion.folderName(release.tag, pkg)
                val dir = File(root, name).toPath().normalize().toFile()
                assertEquals(root, dir.parentFile)
                val shell = VersionFolders.shellPath(root.name, name)
                val line = CommandLines.shellLine(AynRamScriptProfile, AynRamScriptCommands.STOP, shell)
                assertEquals("sh '${root.path}/$name/dropcache_ctl.sh' stop", line)
            }
        }
    }
}
