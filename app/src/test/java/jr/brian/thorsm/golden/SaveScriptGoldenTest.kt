package jr.brian.thorsm.golden

import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.install.ZipInstall
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.SinglePackage
import jr.brian.thorsm.domain.InstalledVersion
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** SaveScript's command lines, probe and install, pinned to literal values and checked-in snapshots. */
class SaveScriptGoldenTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val profile = SaveScriptProfile
    private val folderName = InstalledVersion.folderName(TAG, SinglePackage)
    private val shellFolder = VersionFolders.shellPath(profile.installDir, folderName, profile.legacyFolder)

    @Test
    fun `version folder and shell path`() {
        assertEquals("v0.1.0", folderName)
        assertEquals("/sdcard/Download/SaveScript/v0.1.0", shellFolder)
    }

    @Test
    fun `command lines and launchers`() {
        val lines = profile.commands.joinToString("\n") {
            val line = CommandLines.shellLine(profile, it, shellFolder)
            val detached = CommandLines.detachedShellLine(profile, it, shellFolder)
            "${it.id}|${it.args}|${it.launchers}|${it.isStart}|$line|$detached"
        }
        Golden.check("savescript/commands.txt", lines + "\n")
    }

    @Test
    fun `runtime probe command`() {
        assertEquals(
            "echo \"version=\$(grep -m1 '^VERSION=' /data/local/tmp/savescript/savescript_ctl.sh 2>/dev/null | cut -d= -f2)|" +
                "tuning=|" +
                "pid=\$(cat /data/local/tmp/savescript/watch.lock/pid 2>/dev/null)|" +
                "running=\$(grep -c savescript_watch /proc/\$(cat /data/local/tmp/savescript/watch.lock/pid 2>/dev/null)/cmdline 2>/dev/null)|" +
                "mode=|" +
                "autostart=\$(grep -c savescript_watch /data/boot_start.sh 2>/dev/null)|" +
                "body_md5=\$(md5sum /data/local/tmp/savescript/savescript_ctl.sh 2>/dev/null | cut -c1-32)|" +
                "tuning_md5=\$(md5sum /data/local/tmp/savescript/savescript_watch.sh 2>/dev/null | cut -c1-32)|" +
                "md5_2=\$(md5sum /data/local/tmp/savescript/savescript_service.sh 2>/dev/null | cut -c1-32)\"",
            RuntimeProbe.command(profile.runtime),
        )
    }

    @Test
    fun `a release zip installs with launchers rewritten and the script untouched`() {
        val zip = releaseZip()
        val staging = tmp.newFolder("staging")
        ZipInstall.extract(zip, staging, profile)
        ZipInstall.rewriteLaunchers(staging, "$shellFolder/${profile.entry}", profile)

        val target = File(tmp.newFolder("Download", "SaveScript"), folderName)
        // A reinstall over a folder that has the user's settings, an old status and a file the release dropped.
        target.mkdirs()
        File(target, "savescript.conf").writeText(USER_CONF)
        File(target, "savescript_status.txt").writeText("SAVESCRIPT\n")
        File(target, "savescript_old.sh").writeText("gone")
        ZipInstall.copyInto(staging, target, profile)

        val files = target.listFiles().orEmpty().filter { it.isFile }.sortedBy { it.name }
        val snapshot = buildString {
            files.forEach { file ->
                if (file.name in profile.launchers) {
                    append("== ${file.name}\n").append(file.readText())
                } else {
                    append("== ${file.name} (${file.length()} bytes, ${if (file.name in profile.userFiles) "kept" else "as shipped"})\n")
                }
            }
        }
        Golden.check("savescript/launchers.txt", snapshot)

        assertEquals(USER_CONF, File(target, "savescript.conf").readText())
        assertFalse(File(target, "savescript_old.sh").exists())
        SCRIPT_FILES.forEach { (name, text) -> assertArrayEquals(name, text.toByteArray(), File(target, name).readBytes()) }
        LAUNCHERS.keys.forEach { name ->
            val text = File(target, name).readText()
            assertTrue(name, text.contains("sh '/sdcard/Download/SaveScript/v0.1.0/savescript_ctl.sh' "))
            assertFalse(name, text.contains("find "))
        }
    }

    /** SaveScript.zip as CI builds it: everything under SAVESCRIPT/, the real launchers, stand-ins for the scripts. */
    private fun releaseZip(): File {
        val zip = tmp.newFile("SaveScript.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry(profile.zipRoot))
            out.closeEntry()
            (LAUNCHERS + SCRIPT_FILES).forEach { (name, text) ->
                out.putNextEntry(ZipEntry(profile.zipRoot + name))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
        return zip
    }

    private companion object {
        const val TAG = "v0.1.0"
        const val USER_CONF = "ENABLED=retroarch\n"
        const val FIND = "sh \"\$(find /sdcard/Download/ /sdcard/ -maxdepth 3 -name savescript_ctl.sh 2>/dev/null | head -n 1)\""

        /** The launchers as save-script ships them (8.6-style find lookup). */
        val LAUNCHERS = mapOf(
            "savescript_run.sh" to "# SAVESCRIPT: start watching: back up each emulator after you close it.\n$FIND start > /dev/null 2>&1 &\n",
            "savescript_stop.sh" to "# SAVESCRIPT: stop watching.\n$FIND stop > /dev/null 2>&1 &\n",
            "savescript_now.sh" to "# SAVESCRIPT: back up every enabled emulator now.\n$FIND now > /dev/null 2>&1 &\n",
            "savescript_report.sh" to
                "# SAVESCRIPT: write savescript_report.txt (settings, tools, save folders, log) into this folder.\n" +
                "$FIND report > /dev/null 2>&1 &\n",
            "savescript_autostart_on.sh" to "# SAVESCRIPT: start watching at every boot.\n$FIND autostart on > /dev/null 2>&1 &\n",
            "savescript_autostart_off.sh" to "# SAVESCRIPT: stop starting at boot.\n$FIND autostart off > /dev/null 2>&1 &\n",
            "savescript_uninstall.sh" to
                "# SAVESCRIPT: stop and remove everything outside this folder. Your backups are kept.\n" +
                "$FIND uninstall > /dev/null 2>&1 &\n",
        )

        /** Stand-ins that mention the ctl the way the real scripts do, to prove the rewrite leaves them alone. */
        val SCRIPT_FILES = mapOf(
            "savescript_ctl.sh" to "#!/system/bin/sh\n# sh '<folder>/savescript_ctl.sh' <command>\nVERSION=0.1.0\n",
            "savescript_service.sh" to "# savescript_service.sh\nsh \"\$HERE/savescript_ctl.sh\" now\n",
            "savescript_watch.sh" to "#!/system/bin/sh\n. \"\$RUND/savescript_ctl.sh\" || exit 1\n",
            "savescript_restore.sh" to "# savescript_restore.sh\n",
            "savescript_resolve.sh" to "# savescript_resolve.sh\n",
            "savescript.conf.example" to "DEST=/sdcard/SaveBackups\n",
        )
    }
}
