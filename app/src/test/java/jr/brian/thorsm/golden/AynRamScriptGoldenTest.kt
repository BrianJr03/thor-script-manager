package jr.brian.thorsm.golden

import jr.brian.thorsm.data.github.ReleaseJsonParser
import jr.brian.thorsm.data.install.FolderLock
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.install.ZipInstall
import jr.brian.thorsm.data.log.DropcacheLogParser
import jr.brian.thorsm.data.log.TestLogs
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.ScriptFiles
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.domain.InstalledVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import java.time.LocalDateTime

/**
 * Everything ThorSM derives from AynRamScript's conventions, pinned to literal values and checked-in snapshots, so
 * moving those conventions into a script profile can't change behavior unnoticed.
 */
class AynRamScriptGoldenTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `package keys and order`() {
        assertEquals(listOf("auto", "16gb", "12gb", "8gb"), ScriptPackage.entries.map { it.key })
        assertEquals(listOf("AUTO", "GB16", "GB12", "GB8"), ScriptPackage.entries.map { it.name })
        ScriptPackage.entries.forEach { assertEquals(it, ScriptPackage.fromKey(it.key)) }
        listOf(null, "", "AUTO", "16GB", "32gb", "16", " 16gb").forEach { assertEquals(it, null, ScriptPackage.fromKey(it)) }
    }

    @Test
    fun `folder names`() {
        val tags = listOf("8.0", "8.3", "8.6", "8.10", "v9-beta")
        val names = tags.flatMap { tag -> ScriptPackage.entries.map { InstalledVersion.folderName(tag, it) } }
        assertEquals(
            listOf(
                "8.0-auto", "8.0-16gb", "8.0-12gb", "8.0-8gb", "8.3-auto", "8.3-16gb", "8.3-12gb", "8.3-8gb",
                "8.6-auto", "8.6-16gb", "8.6-12gb", "8.6-8gb", "8.10-auto", "8.10-16gb", "8.10-12gb", "8.10-8gb",
                "v9-beta-auto", "v9-beta-16gb", "v9-beta-12gb", "v9-beta-8gb",
            ),
            names,
        )
        val split = listOf(
            "8.3-16gb", "8.4-auto", "8.0-8gb", "8.6-12gb", "v9-beta-auto", "8.3", "8.3-32gb", "8.3-AUTO", "-16gb",
            "AYNRAMSCRIPT", "aynramscript", "AynRamScript", "", "8.3-",
        ).joinToString("\n") { name -> "$name -> ${InstalledVersion.splitFolderName(name)}" }
        assertEquals(
            """
            8.3-16gb -> (8.3, GB16)
            8.4-auto -> (8.4, AUTO)
            8.0-8gb -> (8.0, GB8)
            8.6-12gb -> (8.6, GB12)
            v9-beta-auto -> (v9-beta, AUTO)
            8.3 -> (8.3, null)
            8.3-32gb -> (8.3, null)
            8.3-AUTO -> (8.3, null)
            -16gb -> (-16gb, null)
            AYNRAMSCRIPT -> (AYNRAMSCRIPT, null)
            aynramscript -> (aynramscript, null)
            AynRamScript -> (AynRamScript, null)
             -> (, null)
            8.3- -> (8.3, null)
            """.trimIndent(),
            split,
        )
        assertEquals("AYNRAMSCRIPT", VersionFolders.LEGACY_FOLDER)
    }

    @Test
    fun `shell paths`() {
        assertEquals("/sdcard/Download/AynRamScript/8.6-auto", VersionFolders.shellPath("AynRamScript", "8.6-auto"))
        assertEquals("/sdcard/Download/aynramscript/8.6-auto", VersionFolders.shellPath("aynramscript", "8.6-auto"))
        assertEquals("/sdcard/Download/AYNRAMSCRIPT", VersionFolders.shellPath("AYNRAMSCRIPT", VersionFolders.LEGACY_FOLDER))
        assertEquals("/sdcard/Download/aynRamScript", VersionFolders.shellPath("aynRamScript", VersionFolders.LEGACY_FOLDER))
    }

    @Test
    fun `asset names map to packages`() {
        val names = listOf(
            "AynRamScript-auto.zip", "AynRamScript-16gb.zip", "AynRamScript-12gb.zip", "AynRamScript-8gb.zip",
            "AynRamScript-8.0-auto.zip", "AynRamScript-8.0-16gb.zip", "AynRamScript-8.0-12gb.zip", "AynRamScript-8.0-8gb.zip",
            "AynRamScript.zip", "AynRamScript-32gb.zip", "AynRamScript-16GB.zip", "AynRamScript-16gb.ZIP",
            "AynRamScript-16gb.tar.gz", "AynRamScript-16gb.zip.sha256", "Source code (zip)", "source.zip", "Other-16gb.zip",
            "16gb.zip", "-auto.zip", "AynRamScript-auto", "", ".zip",
        )
        assertEquals(
            """
            AynRamScript-auto.zip -> AUTO
            AynRamScript-16gb.zip -> GB16
            AynRamScript-12gb.zip -> GB12
            AynRamScript-8gb.zip -> GB8
            AynRamScript-8.0-auto.zip -> AUTO
            AynRamScript-8.0-16gb.zip -> GB16
            AynRamScript-8.0-12gb.zip -> GB12
            AynRamScript-8.0-8gb.zip -> GB8
            AynRamScript.zip -> null
            AynRamScript-32gb.zip -> null
            AynRamScript-16GB.zip -> null
            AynRamScript-16gb.ZIP -> null
            AynRamScript-16gb.tar.gz -> null
            AynRamScript-16gb.zip.sha256 -> null
            Source code (zip) -> null
            source.zip -> null
            Other-16gb.zip -> GB16
            16gb.zip -> GB16
            -auto.zip -> AUTO
            AynRamScript-auto -> null
             -> null
            .zip -> null
            """.trimIndent(),
            names.joinToString("\n") { "$it -> ${ReleaseJsonParser.packageOf(it)}" },
        )
    }

    @Test
    fun `release json keeps only package assets`() {
        val json = """[{"tag_name":"8.6","name":"","published_at":"2026-12-09T06:53:00Z","body":"a\r\nb","assets":[
            {"name":"AynRamScript-auto.zip","browser_download_url":"https://x/auto","size":35217},
            {"name":"AynRamScript-16gb.zip","browser_download_url":"https://x/16","size":1},
            {"name":"notes.txt","browser_download_url":"https://x/n","size":2},
            {"name":"AynRamScript-64gb.zip","browser_download_url":"https://x/64","size":3}]}]"""
        val release = ReleaseJsonParser.parse(json).single()
        assertEquals("8.6", release.name)
        assertEquals("a\nb", release.notes)
        assertEquals(
            "{AUTO=ReleaseAsset(name=AynRamScript-auto.zip, url=https://x/auto, sizeBytes=35217, sha256=null), " +
                "GB16=ReleaseAsset(name=AynRamScript-16gb.zip, url=https://x/16, sizeBytes=1, sha256=null)}",
            release.assets.toString(),
        )
    }

    @Test
    fun `variant for MemTotal at, below and above each threshold`() {
        val ram = listOf(
            Long.MIN_VALUE, -1L, 0L, 1L, 8_000_000L, 9_999_999L, 10_000_000L, 10_000_001L, 11_700_000L,
            13_999_999L, 14_000_000L, 14_000_001L, 15_621_188L, 24_000_000L, Long.MAX_VALUE,
        )
        assertEquals(
            listOf(
                "AUTO", "AUTO", "AUTO", "GB8", "GB8", "GB8", "GB12", "GB12", "GB12",
                "GB12", "GB16", "GB16", "GB16", "GB16", "GB16",
            ),
            ram.map { ScriptPackage.forMemTotal(it).name },
        )
    }

    @Test
    fun `file lists and runtime paths`() {
        assertEquals("AYNRAMSCRIPT/", ScriptFiles.ZIP_ROOT)
        assertEquals("dropcache_ctl.sh", ScriptFiles.CTL)
        assertEquals("dropcache_body.sh", ScriptFiles.BODY)
        assertEquals("dropcache_tuning.sh", ScriptFiles.TUNING)
        assertEquals("dropcache.conf", ScriptFiles.CONF)
        assertEquals("dropcache.conf.example", ScriptFiles.CONF_EXAMPLE)
        assertEquals("dropcache_status.txt", ScriptFiles.STATUS)
        assertEquals("dropcache_report.txt", ScriptFiles.REPORT)
        assertEquals("dropcache_apps.txt", ScriptFiles.APPS)
        assertEquals("dropcache_picker.dex", ScriptFiles.PICKER)
        assertEquals(
            listOf(
                "dropcache_run_plus.sh", "dropcache_run.sh", "dropcache_run_basic.sh", "dropcache_stop.sh",
                "dropcache_report.sh", "dropcache_apps.sh", "dropcache_autostart_on.sh", "dropcache_autostart_off.sh",
                "dropcache_uninstall.sh", "dropcache_update.sh",
            ),
            ScriptFiles.LAUNCHERS,
        )
        assertEquals(listOf("dropcache_ctl.sh", "dropcache_body.sh", "dropcache_tuning.sh"), ScriptFiles.UNTOUCHED.toList())
        assertEquals(
            listOf("dropcache.conf", "dropcache_status.txt", "dropcache_report.txt", "dropcache_apps.txt"),
            ScriptFiles.USER_FILES.toList(),
        )
        assertEquals("/data/local/tmp", ScriptFiles.RUN_DIR)
        assertEquals("/data/local/tmp/dropcache_body.sh", ScriptFiles.RUN_BODY)
        assertEquals("/data/local/tmp/dropcache_tuning.sh", ScriptFiles.RUN_TUNING)
        assertEquals("/data/local/tmp/dropcache_log.txt", ScriptFiles.RUN_LOG)
        assertEquals("/data/local/tmp/dropcache.lock/pid", ScriptFiles.RUN_LOCK_PID)
        assertEquals("/data/local/tmp/dropcache.mode", ScriptFiles.RUN_MODE)
        assertEquals("/data/boot_start.sh", ScriptFiles.BOOT_FILE)
    }

    @Test
    fun `runtime probe command`() {
        assertEquals(
            "echo \"version=\$(grep -m1 '^VERSION=' /data/local/tmp/dropcache_body.sh 2>/dev/null | cut -d= -f2)|" +
                "tuning=\$(grep -m1 '^TUNING=' /data/local/tmp/dropcache_tuning.sh 2>/dev/null | cut -d= -f2)|" +
                "pid=\$(cat /data/local/tmp/dropcache.lock/pid 2>/dev/null)|" +
                "running=\$(grep -c dropcache_body /proc/\$(cat /data/local/tmp/dropcache.lock/pid 2>/dev/null)/cmdline 2>/dev/null)|" +
                "mode=\$(cat /data/local/tmp/dropcache.mode 2>/dev/null)|" +
                "autostart=\$(grep -c dropcache_body /data/boot_start.sh 2>/dev/null)|" +
                "body_md5=\$(md5sum /data/local/tmp/dropcache_body.sh 2>/dev/null | cut -c1-32)|" +
                "tuning_md5=\$(md5sum /data/local/tmp/dropcache_tuning.sh 2>/dev/null | cut -c1-32)|" +
                "folder=\$(head -n 1 /data/local/tmp/dropcache.folder 2>/dev/null)\"",
            RuntimeProbe.COMMAND,
        )
    }

    @Test
    fun `command lines and launchers`() {
        val folder = "/sdcard/Download/AynRamScript/8.6-auto"
        val profile = AynRamScriptProfile
        val lines = profile.commands.joinToString("\n") {
            val line = CommandLines.shellLine(profile, it, folder)
            val detached = CommandLines.detachedShellLine(profile, it, folder)
            "${it.id}|${it.args}|${it.launchers}|${it.isStart}|$line|$detached"
        }
        Golden.check("aynramscript/commands.txt", lines + "\n")
    }

    @Test
    fun `rewritten launchers, 8_3 and 8_6`() {
        listOf("8.3", "8.6").forEach { version ->
            val dir = tmp.newFolder(version)
            val zip = File(requireNotNull(javaClass.classLoader?.getResource("zips/AynRamScript-$version-auto.zip")).toURI())
            ZipInstall.extract(zip, dir)
            ZipInstall.rewriteLaunchers(dir, "/sdcard/Download/AynRamScript/$version-auto/dropcache_ctl.sh")
            val files = dir.listFiles().orEmpty().filter { it.isFile }.sortedBy { it.name }
            val snapshot = buildString {
                files.forEach { file ->
                    if (file.name in ScriptFiles.LAUNCHERS) {
                        append("== ${file.name}\n").append(file.readText())
                    } else {
                        append("== ${file.name} (${file.length()} bytes, md5 ${md5(file)}, as shipped)\n")
                    }
                }
            }
            Golden.check("aynramscript/launchers-$version.txt", snapshot)
        }
    }

    @Test
    fun `rewritten launchers, 9_4 keeps the lock argument`() {
        val dir = tmp.newFolder("9.4")
        val fixtures = File(requireNotNull(javaClass.classLoader?.getResource("launchers/9.4")).toURI())
        fixtures.listFiles().orEmpty().forEach { it.copyTo(File(dir, it.name)) }
        ZipInstall.rewriteLaunchers(dir, "/sdcard/Download/AynRamScript/9.4-auto/dropcache_ctl.sh")
        val snapshot = dir.listFiles().orEmpty().sortedBy { it.name }.joinToString("") { "== ${it.name}\n${it.readText()}" }
        Golden.check("aynramscript/launchers-9.4.txt", snapshot)
        assertTrue(File(dir, "dropcache_run_plus.sh").readText().contains("/9.4-auto/dropcache_ctl.sh' start plus lock > "))
        assertTrue(File(dir, "dropcache_run_basic.sh").readText().contains("/9.4-auto/dropcache_ctl.sh' start lock > "))
    }

    @Test
    fun `the unlock line`() {
        val spec = requireNotNull(AynRamScriptProfile.lock)
        assertEquals("sh '/data/local/tmp/dropcache_ctl.sh' unlock", FolderLock.unlockLine(AynRamScriptProfile, spec))
        assertEquals(
            "grep -q '^LOCKF=' '/data/local/tmp/dropcache_ctl.sh' 2>/dev/null && echo yes",
            FolderLock.knowsUnlockLine(AynRamScriptProfile, spec),
        )
    }

    @Test
    fun `log parser output for every real log`() {
        val parser = DropcacheLogParser(LocalDateTime.of(2026, 12, 8, 12, 0))
        LOGS.forEach { name ->
            val parsed = parser.parse(TestLogs.read(name))
            val snapshot = buildString {
                append("events ${parsed.events.size}\n")
                parsed.events.forEach { append(it).append('\n') }
                append("sessions ${parsed.sessions.size}\n")
                parsed.sessions.forEach { append(it).append('\n') }
            }
            Golden.check("logs/${name.removeSuffix(".txt")}.golden", snapshot)
        }
    }

    private fun md5(file: File): String =
        MessageDigest.getInstance("MD5").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    private companion object {
        val LOGS = listOf(
            "real_v1_0741.txt", "real_v72_1201.txt", "real_v7plus_1107.txt", "real_v80_1201.txt", "real_v82_1206.txt",
            "real_v82_game_1206.txt", "real_v82_locked_1206.txt", "real_v82_revert_1207.txt", "real_v83_1207.txt",
        )
    }
}
