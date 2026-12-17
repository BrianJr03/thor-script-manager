package jr.brian.thorsm.data.profile

import jr.brian.thorsm.data.github.ReleaseJsonParser
import jr.brian.thorsm.data.integrity.FolderHashes
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.data.script.SinglePackage
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.data.script.packages
import jr.brian.thorsm.data.script.releasePackage
import jr.brian.thorsm.domain.InstalledVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class SaveScriptProfileTest {
    private val profile = SaveScriptProfile

    @Test
    fun `SaveScript is built in, valid, and the default`() {
        assertEquals(listOf("aynramscript", "savescript"), ProfileRegistry.BUILT_IN.map { it.id })
        assertEquals(emptyList<String>(), ProfileValidator.problems(profile))
        val registry = ProfileRegistry()
        assertSame(profile, registry.default)
        assertSame(profile, registry.get("savescript"))
    }

    @Test
    fun `capabilities hide what SaveScript does not have`() {
        assertEquals(
            ProfileCapabilities(
                watchedApps = false, watchedEmulators = true, games = true, liveMemory = false, modes = false,
                performanceLog = true, processStats = true, report = true, snapshots = true, uninstall = true, appBackups = true,
                syncGroups = true,
            ),
            profile.capabilities,
        )
    }

    @Test
    fun `the watch list is savescript_conf's ENABLED and EMU_ lines`() {
        assertEquals(WatchListSpec(enabledKey = "ENABLED", itemPrefix = "EMU_", emptyMeansAll = true), profile.watchList)
        assertEquals("savescript.conf", profile.config?.file)
        assertEquals("savescript.conf.example", profile.config?.example)
        assertNull(AynRamScriptProfile.watchList)
    }

    @Test
    fun `commands keep their ids and the shared ones match AynRamScript`() {
        assertEquals(
            listOf(
                "START", "STOP", "BACKUP_NOW", "REPORT", "LIST", "GAMES", "RESTORE", "MOVE_PLAN", "MOVE", "EXPORT", "IMPORT_PLAN", "IMPORT",
                "APP_LIST", "APP_BACKUP", "APP_RESTORE", "SYNC_STATUS", "SYNC", "AUTOSTART_ON", "AUTOSTART_OFF", "UNINSTALL",
            ),
            profile.commands.map { it.id },
        )
        // Export and import read their request from a file too (the path can hold spaces) and answer in one file.
        val transfer = requireNotNull(profile.snapshots)
        assertSame(SaveScriptCommands.EXPORT, profile.exportCommand(transfer))
        assertSame(SaveScriptCommands.IMPORT_PLAN, profile.importPlanCommand(transfer))
        assertSame(SaveScriptCommands.IMPORT, profile.importCommand(transfer))
        assertEquals("savescript_export_request.txt", transfer.exportRequestFile)
        assertEquals("savescript_import_request.txt", transfer.importRequestFile)
        assertTrue("savescript_transfer.txt" in profile.userFiles)
        assertEquals("savescript_transfer.txt", SaveScriptCommands.IMPORT_PLAN.outputFile)
        // The copy's dry run and run read their request from a file, so the key never is an argument.
        val snapshots = requireNotNull(profile.snapshots)
        assertSame(SaveScriptCommands.MOVE_PLAN, profile.movePlanCommand(snapshots))
        assertSame(SaveScriptCommands.MOVE, profile.moveCommand(snapshots))
        assertEquals("savescript_move_request.txt", snapshots.moveRequestFile)
        assertTrue("savescript_move.txt" in profile.userFiles)
        listOf("START", "STOP", "REPORT", "AUTOSTART_ON", "AUTOSTART_OFF", "UNINSTALL").forEach { id ->
            assertEquals(id, AynRamScriptProfile.command(id)?.kind, profile.command(id)?.kind)
        }
        assertNull(profile.command("START")?.mode)
        assertSame(SaveScriptCommands.START, profile.firstCommand(CommandKind.START))
        assertSame(SaveScriptCommands.AUTOSTART_ON, profile.toggleCommand(on = true))
        // Every launcher a command names ships in the release.
        profile.commands.flatMap { it.launchers }.forEach { assertTrue(it, it in profile.launchers) }
    }

    @Test
    fun `one package, matched by its exact asset name`() {
        assertEquals(listOf(SinglePackage), profile.packages)
        assertSame(SinglePackage, ReleaseJsonParser.packageOf("SaveScript.zip", profile))
        listOf("SaveScript-auto.zip", "savescript.zip", "SaveScript.zip.sha256", "AynRamScript-auto.zip", "").forEach {
            assertNull(it, ReleaseJsonParser.packageOf(it, profile))
        }
        // And the other way round: AynRamScript never takes SaveScript's zip.
        assertNull(ReleaseJsonParser.packageOf("SaveScript.zip", AynRamScriptProfile))
        assertSame(SinglePackage, profile.releasePackage(null))
        assertNull(profile.releasePackage("auto"))
        assertSame(ScriptPackage.AUTO, AynRamScriptProfile.releasePackage("auto"))
        assertNull(AynRamScriptProfile.releasePackage(null))
    }

    @Test
    fun `release json keeps SaveScript zip`() {
        val json = """[{"tag_name":"v0.1.0","name":"SaveScript v0.1.0","assets":[
            {"name":"SaveScript.zip","browser_download_url":"https://x/s","size":40000},
            {"name":"AynRamScript-auto.zip","browser_download_url":"https://x/a","size":1}]}]"""
        val release = ReleaseJsonParser.parse(json, profile).single()
        assertEquals("v0.1.0", release.tag)
        assertEquals(setOf(SinglePackage), release.assets.keys)
        assertEquals("https://x/s", release.assets[SinglePackage]?.url)
    }

    @Test
    fun `version folders are named by the tag alone`() {
        assertEquals("v0.1.0", InstalledVersion.folderName("v0.1.0", SinglePackage))
        assertEquals("v0.1.0" to SinglePackage, InstalledVersion.splitFolderName("v0.1.0", profile))
        assertEquals("0.2.0-rc1" to SinglePackage, InstalledVersion.splitFolderName("0.2.0-rc1", profile))
    }

    @Test
    fun `the status parser reads savescript_status_txt`() {
        val text = """
            SAVESCRIPT
            2026-12-09 10:15:02  running (pid 4242)
            autostart: on

            This file is rewritten every time one of the files in this folder is run.

            Last lines of the log:
            12-09 10:15:02 watch: started (pid 4242)
        """.trimIndent()
        val status = requireNotNull(StatusFile.parse(text))
        assertEquals(LocalDateTime.of(2026, 12, 9, 10, 15, 2), status.time)
        assertEquals("running (pid 4242)", status.state)
        assertTrue(status.isRunningState)
        assertNull(status.mode)
        assertEquals(true, status.autostart)
        assertEquals("12-09 10:15:02 watch: started (pid 4242)", status.logTail)
        assertFalse(requireNotNull(StatusFile.parse(text.replace("running (pid 4242)", "stopped"))).isRunningState)
    }

    @Test
    fun `asset patterns and variants must agree`() {
        assertTrue(ProfileValidator.problems(profile.copy(assetPattern = "SaveScript-{variant}.zip")).isNotEmpty())
        assertTrue(ProfileValidator.problems(profile.copy(assetPattern = "Save Script.zip")).isNotEmpty())
        assertTrue(ProfileValidator.problems(AynRamScriptProfile.copy(assetPattern = "AynRamScript.zip")).isNotEmpty())
    }

    @Test
    fun `app backups read a request file and write files the folder check leaves out`() {
        val apps = requireNotNull(profile.appBackups)
        assertSame(SaveScriptCommands.APP_LIST, profile.appListCommand(apps))
        assertSame(SaveScriptCommands.APP_BACKUP, profile.appBackupCommand(apps))
        assertSame(SaveScriptCommands.APP_RESTORE, profile.appRestoreCommand(apps))
        assertTrue(SaveScriptCommands.APP_RESTORE.id in requireNotNull(profile.progress).commandIds)
        assertEquals("APP_KEEP", apps.keepKey)
        assertEquals(3, apps.defaultKeep)
        assertEquals(KeyedValue("savescript.conf.example", "APP_KEEP"), apps.since)
        assertEquals(setOf("gamehub.lite", "app.gamenative"), apps.gameFilesApps)
        val excluded = FolderHashes.excludedNames(profile)
        listOf(
            "savescript_app_request.txt", "savescript_apps.txt", "savescript_apps.txt.tmp", "savescript_progress.txt",
            "savescript_progress.txt.tmp",
        ).forEach { assertTrue(it, it in excluded) }
        // Without the snapshots it backs up next to, or with a request file that isn't a user file, it isn't valid.
        assertTrue(ProfileValidator.problems(profile.copy(snapshots = null)).isNotEmpty())
        assertTrue(ProfileValidator.problems(profile.copy(userFiles = profile.userFiles - apps.requestFile)).isNotEmpty())
        assertFalse(AynRamScriptProfile.capabilities.appBackups)
    }
}
