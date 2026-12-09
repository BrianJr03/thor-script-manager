package jr.brian.thorsm.data

import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.ActiveProfileStore
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.data.settings.TestDataStores
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** AynRamScript and SaveScript on one device: each sees only its own autostart line, process, folders and settings. */
class SaveScriptCoexistenceTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val ayn = AynRamScriptProfile
    private val save = SaveScriptProfile

    @Test
    fun `each probe reports only its own autostart line`() {
        assumeTrue(File(SH).canExecute())
        val cases = mapOf(
            listOf(AYN_BOOT_LINE, SAVE_BOOT_LINE) to (true to true),
            listOf(AYN_BOOT_LINE) to (true to false),
            listOf(SAVE_BOOT_LINE) to (false to true),
            emptyList<String>() to (false to false),
        )
        cases.forEach { (lines, expected) ->
            val boot = tmp.newFile().apply { writeText((listOf("#!/system/bin/sh") + lines).joinToString("\n") + "\n") }
            assertEquals("$lines AynRamScript", expected.first, probe(ayn, boot).autostart)
            assertEquals("$lines SaveScript", expected.second, probe(save, boot).autostart)
        }
    }

    @Test
    fun `each cmdline match finds only its own background process`() {
        assumeTrue(File(SH).canExecute())
        val processes = mapOf(
            "sh\u0000/data/local/tmp/dropcache_body.sh\u0000plus\u0000" to ayn,
            "sh\u0000/data/local/tmp/savescript/savescript_watch.sh\u0000" to save,
            // A one-shot SaveScript run (now, restore) is not the watcher.
            "sh\u0000/sdcard/Download/SaveScript/v0.1.0/savescript_ctl.sh\u0000now\u0000all\u0000" to null,
            "sh\u0000/sdcard/Download/AynRamScript/8.6-auto/dropcache_ctl.sh\u0000start\u0000plus\u0000" to null,
        )
        processes.forEach { (cmdline, owner) ->
            val file = tmp.newFile().apply { writeBytes(cmdline.toByteArray()) }
            listOf(ayn, save).forEach { profile ->
                val count = run("grep -c ${profile.runtime.cmdlineMatch} '${file.absolutePath}'").trim().toIntOrNull() ?: 0
                assertEquals("${profile.id} on ${cmdline.replace('\u0000', ' ')}", profile == owner, count > 0)
            }
        }
    }

    @Test
    fun `runtime folders and boot matches never overlap`() {
        assertEquals("/data/local/tmp", ayn.runtime.dir)
        assertEquals("/data/local/tmp/savescript", save.runtime.dir)
        assertEquals(ayn.runtime.bootHook, save.runtime.bootHook)
        assertFalse(SAVE_BOOT_LINE.contains(requireNotNull(ayn.runtime.bootMatch)))
        assertFalse(AYN_BOOT_LINE.contains(requireNotNull(save.runtime.bootMatch)))
        val aynRuntimeFiles = listOfNotNull(ayn.runtime.pidFile, ayn.runtime.modeFile, ayn.runtime.logFile) + ayn.runtime.fingerprintFiles
        val saveRuntimeFiles = listOfNotNull(save.runtime.pidFile, save.runtime.logFile) + save.runtime.fingerprintFiles
        assertTrue((aynRuntimeFiles.map(ayn.runtime::path) intersect saveRuntimeFiles.map(save.runtime::path).toSet()).isEmpty())
        assertTrue((ayn.launchers + ayn.scriptFiles + ayn.userFiles intersect (save.launchers + save.scriptFiles + save.userFiles).toSet()).isEmpty())
    }

    @Test
    fun `install roots and scans stay separate`() {
        val download = tmp.newFolder("Download")
        File(download, "AynRamScript/8.6-auto").apply { mkdirs() }.resolve(ayn.entry).writeText("x")
        File(download, "SaveScript/v0.1.0").apply { mkdirs() }.resolve(save.entry).writeText("VERSION=0.1.0\n")
        val aynFolders = VersionFolders(Dispatchers.IO, ayn) { download }
        val saveFolders = VersionFolders(Dispatchers.IO, save) { download }
        assertEquals(File(download, "SaveScript"), saveFolders.root)
        assertEquals("/sdcard/Download/SaveScript/v0.1.0", saveFolders.shellPath("v0.1.0"))
        TestDataStores.use(tmp.root.resolve("scan.preferences_pb")) { _, _ ->
            assertEquals(listOf("8.6-auto"), aynFolders.scan().map { it.folderName })
            val saved = saveFolders.scan().single()
            assertEquals("v0.1.0", saved.tag)
            // The ctl is the first fingerprint; the watcher and service are missing from this folder.
            assertEquals(3, saved.fingerprints.size)
            assertEquals(listOf(null, null), saved.fingerprints.drop(1))
        }
    }

    @Test
    fun `settings stay per profile`() {
        TestDataStores.use(tmp.root.resolve("thorsm.preferences_pb")) { store, scope ->
            val settings = SettingsStore(store, ActiveProfileStore(store, ProfileRegistry(), scope))
            settings.setDefaultPackage(DefaultPackage.MATCH_RAM, ayn.id)
            settings.setReleaseAlerts(true, save.id)
            assertEquals(DefaultPackage.MATCH_RAM, settings.settingsFor(ayn.id).first().defaultPackage)
            assertFalse(settings.settingsFor(ayn.id).first().releaseAlerts)
            assertEquals(DefaultPackage.AUTO, settings.settingsFor(save.id).first().defaultPackage)
            assertTrue(settings.settingsFor(save.id).first().releaseAlerts)
        }
    }

    /** [profile]'s real probe command, run by a host shell with its boot hook pointed at [boot]. */
    private fun probe(profile: ScriptProfile, boot: File): RuntimeProbe {
        val runtime = profile.runtime.copy(bootHook = boot.absolutePath)
        return RuntimeProbe.parse(run(RuntimeProbe.command(runtime)), runtime.fingerprintFiles.size)
    }

    private fun run(command: String): String {
        val process = ProcessBuilder(SH, "-c", command).redirectErrorStream(true).start()
        val out = process.inputStream.bufferedReader().readText()
        process.waitFor()
        return out
    }

    private companion object {
        const val SH = "/bin/sh"
        const val AYN_BOOT_LINE = "sh /data/local/tmp/dropcache_body.sh plus > /dev/null 2>&1 &"
        const val SAVE_BOOT_LINE = "sh /data/local/tmp/savescript/savescript_watch.sh >/dev/null 2>&1 & # savescript"
    }
}
