package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.script.ScriptFiles
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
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

    private fun releaseZip(version: String = "8.3"): File =
        File(requireNotNull(javaClass.classLoader?.getResource("zips/AynRamScript-$version-auto.zip")).toURI())

    /** What each launcher passes to dropcache_ctl.sh, the same in every release. */
    private val launcherArgs = mapOf(
        ScriptFiles.RUN_PLUS to "start plus",
        ScriptFiles.RUN to "start",
        ScriptFiles.RUN_BASIC to "start",
        ScriptFiles.STOP to "stop",
        ScriptFiles.REPORT_LAUNCHER to "report",
        ScriptFiles.APPS_LAUNCHER to "apps",
        ScriptFiles.AUTOSTART_ON to "autostart on",
        ScriptFiles.AUTOSTART_OFF to "autostart off",
        ScriptFiles.UNINSTALL to "uninstall",
    )

    private val shipped83 = setOf(
        ScriptFiles.RUN_PLUS, ScriptFiles.RUN, ScriptFiles.STOP, ScriptFiles.REPORT_LAUNCHER, ScriptFiles.APPS_LAUNCHER,
        ScriptFiles.AUTOSTART_ON, ScriptFiles.AUTOSTART_OFF, ScriptFiles.UNINSTALL,
    )
    private val shipped86 = setOf(
        ScriptFiles.RUN_PLUS, ScriptFiles.RUN_BASIC, ScriptFiles.STOP, ScriptFiles.REPORT_LAUNCHER, ScriptFiles.UNINSTALL,
    )

    private fun install(version: String, ctlPath: String = ctl): File {
        val dir = tmp.newFolder("$version-auto")
        ZipInstall.extract(releaseZip(version), dir)
        ZipInstall.rewriteLaunchers(dir, ctlPath)
        return dir
    }

    private val startLaunchers = setOf(ScriptFiles.RUN_PLUS, ScriptFiles.RUN, ScriptFiles.RUN_BASIC)

    private fun prefix(name: String): String = if (name in startLaunchers) "$NEWEST " else ""

    /**
     * Every launcher is its comment line, then `sh '<ctl>' <args> > /dev/null 2>&1 &`, byte for byte, with
     * `AYNRAM_NEWEST=1` in front for the starts.
     */
    private fun assertLaunchersRewritten(version: String, shipped: Set<String>) {
        val dir = install(version)
        assertTrue(File(dir, ScriptFiles.CTL).isFile)
        assertFalse(File(dir, "AYNRAMSCRIPT").exists())
        assertEquals(shipped, ScriptFiles.LAUNCHERS.filter { File(dir, it).isFile }.toSet())
        ZipFile(releaseZip(version)).use { zip ->
            shipped.forEach { name ->
                val original = zip.getInputStream(zip.getEntry(ScriptFiles.ZIP_ROOT + name)).readBytes().decodeToString()
                val comment = original.lineSequence().first().trimEnd('\r')
                assertTrue("$version $name comment", comment.startsWith("# AYNRAMSCRIPT:"))
                val expected = "$comment\n${prefix(name)}sh '$ctl' ${launcherArgs.getValue(name)} > /dev/null 2>&1 &\n"
                assertArrayEquals("$version $name", expected.toByteArray(), File(dir, name).readBytes())
            }
        }
    }

    @Test
    fun `real 8_3 zip installs flat with launchers rewritten`() = assertLaunchersRewritten("8.3", shipped83)

    @Test
    fun `real 8_6 zip installs flat with launchers rewritten`() = assertLaunchersRewritten("8.6", shipped86)

    @Test
    fun `script files are byte for byte the zip's`() {
        listOf("8.3", "8.6").forEach { version ->
            val dir = install(version)
            ZipFile(releaseZip(version)).use { zip ->
                zip.entries().asSequence().filter { !it.isDirectory }.forEach { entry ->
                    val name = entry.name.removePrefix(ScriptFiles.ZIP_ROOT)
                    if (name in ScriptFiles.LAUNCHERS) return@forEach
                    assertArrayEquals("$version $name", zip.getInputStream(entry).readBytes(), File(dir, name).readBytes())
                }
            }
        }
    }

    /** Runs each rewritten launcher with /bin/sh against a stand-in dropcache_ctl.sh that records its arguments. */
    @Test
    fun `rewritten launchers run the version's dropcache_ctl_sh`() {
        assumeTrue(File(SH).canExecute())
        listOf("8.3" to shipped83, "8.6" to shipped86).forEach { (version, shipped) ->
            val folder = tmp.newFolder("$version with space")
            val stub = File(folder, ScriptFiles.CTL)
            val dir = install(version, stub.absolutePath)
            shipped.forEach { name ->
                val out = File(folder, "args.txt").apply { delete() }
                stub.writeText("echo \"\$AYNRAM_NEWEST|$@\" > '${out.absolutePath}'\n")
                val process = ProcessBuilder(SH, File(dir, name).absolutePath).redirectErrorStream(true).start()
                assertEquals("$version $name exit", 0, process.waitFor())
                // The launcher backgrounds the script, so wait for it to write.
                val deadline = System.currentTimeMillis() + RUN_WAIT_MS
                while (!(out.isFile && out.readText().isNotEmpty()) && System.currentTimeMillis() < deadline) Thread.sleep(POLL_MS)
                val newest = if (name in startLaunchers) NEWEST.substringAfter('=') else ""
                assertEquals("$version $name", "$newest|${launcherArgs.getValue(name)}", out.readText().trim())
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

    private companion object {
        const val SH = "/bin/sh"
        const val NEWEST = "AYNRAM_NEWEST=1"
        const val RUN_WAIT_MS = 5_000L
        const val POLL_MS = 20L
    }
}
