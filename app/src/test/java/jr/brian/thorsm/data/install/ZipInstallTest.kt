package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.script.ScriptFiles
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ZipInstallTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val ctl = "/sdcard/Download/AynRamScript/8.3-auto/dropcache_ctl.sh"

    private fun releaseZip(): File = File(requireNotNull(javaClass.classLoader?.getResource("zips/AynRamScript-8.3-auto.zip")).toURI())

    @Test
    fun `real 8_3 zip installs flat with launchers rewritten`() {
        val dir = tmp.newFolder("8.3-auto")
        ZipInstall.extract(releaseZip(), dir)
        ZipInstall.rewriteLaunchers(dir, ctl)

        assertTrue(File(dir, ScriptFiles.CTL).isFile)
        assertFalse(File(dir, "AYNRAMSCRIPT").exists())
        ScriptFiles.LAUNCHERS.forEach { name ->
            val text = File(dir, name).readText()
            assertTrue("$name points at the version folder", text.contains("sh $ctl "))
            assertFalse("$name has no old path", text.contains("/sdcard/Download/AYNRAMSCRIPT/"))
            assertFalse("$name has no CR", text.contains('\r'))
            assertEquals("$name stays 2 lines", 2, text.trimEnd().lines().size)
        }
        assertTrue(File(dir, ScriptFiles.RUN_PLUS).readText().contains("dropcache_ctl.sh start plus > /dev/null 2>&1 &"))
    }

    @Test
    fun `script files are byte for byte the zip's`() {
        val dir = tmp.newFolder("8.3-auto")
        ZipInstall.extract(releaseZip(), dir)
        ZipInstall.rewriteLaunchers(dir, ctl)
        ZipFile(releaseZip()).use { zip ->
            ScriptFiles.UNTOUCHED.forEach { name ->
                val original = zip.getInputStream(zip.getEntry(ScriptFiles.ZIP_ROOT + name)).readBytes()
                assertArrayEquals(name, original, File(dir, name).readBytes())
            }
        }
    }

    @Test(expected = IOException::class)
    fun `zip slip is refused`() {
        val zip = tmp.newFile("evil.zip")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("AYNRAMSCRIPT/../../evil.sh"))
            it.write("x".toByteArray())
            it.closeEntry()
        }
        ZipInstall.extract(zip, tmp.newFolder("out"))
    }

    @Test(expected = IOException::class)
    fun `zip without the script is refused`() {
        val zip = tmp.newFile("empty.zip")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("other/readme.txt"))
            it.write("x".toByteArray())
            it.closeEntry()
        }
        ZipInstall.extract(zip, tmp.newFolder("out"))
    }

    @Test
    fun `reinstall keeps user files and drops files no longer shipped`() {
        val staging = tmp.newFolder("staging")
        ZipInstall.extract(releaseZip(), staging)
        val target = tmp.newFolder("8.3-auto")
        File(target, ScriptFiles.CONF).writeText("APPS=a.b")
        File(target, "old_launcher.sh").writeText("x")
        File(target, ScriptFiles.CTL).writeText("stale")
        ZipInstall.copyInto(staging, target)
        assertEquals("APPS=a.b", File(target, ScriptFiles.CONF).readText())
        assertFalse(File(target, "old_launcher.sh").exists())
        assertArrayEquals(File(staging, ScriptFiles.CTL).readBytes(), File(target, ScriptFiles.CTL).readBytes())
    }

    @Test
    fun `tags sort numerically`() {
        val tags = listOf("8.9", "8.10", "8.2", "AYNRAMSCRIPT")
        assertEquals(listOf("AYNRAMSCRIPT", "8.10", "8.9", "8.2"), tags.sortedByDescending(VersionFolders::versionKey))
    }
}
