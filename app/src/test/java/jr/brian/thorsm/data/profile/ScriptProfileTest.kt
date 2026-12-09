package jr.brian.thorsm.data.profile

import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.install.LauncherRewriter
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.install.ZipInstall
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.ScriptPackage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ScriptProfileTest {
    @get:Rule
    val tmp = TemporaryFolder()

    /** A made-up second script, laid out like the planned thor-save-backup, to show nothing is AynRamScript-only. */
    private val other = AynRamScriptProfile.copy(
        id = "savebackup",
        name = "ThorSaveBackup",
        repo = "someone/thor-save-backup",
        assetPattern = "ThorSaveBackup_{variant}.tar",
        zipRoot = "THORSAVEBACKUP/",
        installDir = "ThorSaveBackup",
        legacyFolder = null,
        variants = listOf(ScriptVariant("all", "All", match = null)),
        autoVariant = "all",
        entry = "savebackup_ctl.sh",
        launchers = listOf("savebackup_run.sh", "savebackup_stop.sh"),
        scriptFiles = listOf("savebackup_ctl.sh"),
        userFiles = listOf("savebackup.conf", "savebackup_status.txt"),
    )

    @Test
    fun `AynRamScript packages are the profile's variants`() {
        assertEquals(AynRamScriptProfile.variants.map { it.key }, ScriptPackage.entries.map { it.key })
        assertEquals(AynRamScriptProfile.variants, ScriptPackage.entries.map { it.variant })
        assertEquals(AynRamScriptVariants.AUTO.key, AynRamScriptProfile.autoVariant)
    }

    @Test
    fun `variant ranges have no gaps or overlaps above zero`() {
        val ranged = AynRamScriptProfile.variants.mapNotNull { it.match }
        listOf(1L, 9_999_999L, 10_000_000L, 13_999_999L, 14_000_000L, Long.MAX_VALUE).forEach { kb ->
            assertEquals("$kb", 1, ranged.count { it.matches(kb) })
        }
    }

    @Test
    fun `variant match bounds`() {
        val match = VariantMatch(minRamKb = 10, maxRamKb = 20)
        assertFalse(match.matches(9))
        assertTrue(match.matches(10))
        assertTrue(match.matches(19))
        assertFalse(match.matches(20))
        assertTrue(VariantMatch().matches(Long.MIN_VALUE))
    }

    @Test
    fun `asset matching follows the pattern's suffix and separator`() {
        assertEquals("all", other.variantKeyOf("ThorSaveBackup_all.tar"))
        assertEquals("all", other.variantKeyOf("ThorSaveBackup_1.0_all.tar"))
        assertNull(other.variantKeyOf("ThorSaveBackup-all.tar"))
        assertNull(other.variantKeyOf("ThorSaveBackup_all.zip"))
        assertEquals("all", other.copy(assetPattern = "{variant}.zip").variantKeyOf("all.zip"))
        assertNull(other.copy(assetPattern = "ThorSaveBackup.zip").variantKeyOf("ThorSaveBackup.zip"))
    }

    @Test
    fun `RAM picks the auto variant when unknown or unmatched`() {
        assertEquals("all", other.variantForMemTotal(0))
        assertEquals("all", other.variantForMemTotal(16_000_000))
        assertNull(other.copy(autoVariant = null).variantForMemTotal(16_000_000))
    }

    @Test
    fun `install root matches the existing folder in any case`() {
        assertEquals("AynRamScript", VersionFolders.rootName(emptyList(), "AynRamScript"))
        assertEquals("AYNRAMSCRIPT", VersionFolders.rootName(listOf("Movies", "AYNRAMSCRIPT"), "AynRamScript"))
        assertEquals("aynramscript", VersionFolders.rootName(listOf("aynramscript"), "AynRamScript"))
        assertEquals("AynRamScript", VersionFolders.rootName(listOf("AynRamScript2", "AYN"), "AynRamScript"))
    }

    @Test
    fun `releases url comes from the repo`() {
        assertEquals(
            "https://api.github.com/repos/asa07-salihg/AynRamScript/releases?per_page=30",
            GitHubReleasesClient.releasesUrl(AynRamScriptProfile),
        )
        assertEquals("https://api.github.com/repos/someone/thor-save-backup/releases?per_page=30", GitHubReleasesClient.releasesUrl(other))
    }

    @Test
    fun `the probe command is built from the runtime spec`() {
        assertEquals(RuntimeProbe.COMMAND, RuntimeProbe.command(AynRamScriptProfile.runtime))
        val moved = RuntimeProbe.command(AynRamScriptProfile.runtime.copy(dir = "/data/local/tmp/x"))
        assertTrue(moved.contains("md5sum /data/local/tmp/x/dropcache_body.sh "))
        assertFalse(moved.contains("/data/local/tmp/dropcache"))
    }

    @Test
    fun `another profile installs from its own zip root and rewrites only its launchers`() {
        val zip = tmp.newFile("other.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            mapOf(
                "THORSAVEBACKUP/savebackup_ctl.sh" to "echo ctl\n",
                "THORSAVEBACKUP/savebackup_run.sh" to "# run\nsh /sdcard/THORSAVEBACKUP/savebackup_ctl.sh start > /dev/null 2>&1 &\n",
                "THORSAVEBACKUP/notes.sh" to "sh /sdcard/THORSAVEBACKUP/savebackup_ctl.sh start\n",
                "AYNRAMSCRIPT/dropcache_ctl.sh" to "not ours\n",
            ).forEach { (name, text) ->
                out.putNextEntry(ZipEntry(name))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
        val dir = tmp.newFolder("1.0-all")
        ZipInstall.extract(zip, dir, other)
        ZipInstall.rewriteLaunchers(dir, "/sdcard/Download/ThorSaveBackup/1.0-all/savebackup_ctl.sh", other)
        assertEquals(setOf("savebackup_ctl.sh", "savebackup_run.sh", "notes.sh"), dir.list()?.toSet())
        assertEquals(
            "# run\nsh '/sdcard/Download/ThorSaveBackup/1.0-all/savebackup_ctl.sh' start > /dev/null 2>&1 &\n",
            File(dir, "savebackup_run.sh").readText(),
        )
        assertEquals("sh /sdcard/THORSAVEBACKUP/savebackup_ctl.sh start\n", File(dir, "notes.sh").readText())
    }

    @Test
    fun `launcher rewriting uses the given entry name`() {
        assertNull(LauncherRewriter.rewrite("sh /x/dropcache_ctl.sh stop", "/y/savebackup_ctl.sh", "savebackup_ctl.sh"))
        assertEquals("sh '/y/savebackup_ctl.sh' stop", LauncherRewriter.rewrite("sh /x/savebackup_ctl.sh stop", "/y/savebackup_ctl.sh", "savebackup_ctl.sh"))
    }
}
