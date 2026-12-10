package jr.brian.thorsm.data.profile

import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.script.CommandLines
import jr.brian.thorsm.ui.CommandPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SaveScript's `restore <emu> <id>`: its arguments, the ids it refuses, and where it (doesn't) show up. */
class RestoreCommandTest {
    private val profile = SaveScriptProfile
    private val shell = VersionFolders.shellPath(profile.installDir, "v0.1.4", profile.legacyFolder)

    @Test
    fun `restore takes the emulator and snapshot as quoted words after its args`() {
        val command = SaveScriptCommands.restore("dolphin", "2026-12-09_222144")!!
        assertEquals("RESTORE", command.id)
        assertEquals(CommandKind.RESTORE, command.kind)
        assertEquals("restore 'dolphin' '2026-12-09_222144'", command.args)
        assertEquals(emptyList<String>(), command.launchers)
        assertEquals(
            "sh '/sdcard/Download/SaveScript/v0.1.4/savescript_ctl.sh' restore 'dolphin' '2026-12-09_222144'",
            CommandLines.shellLine(profile, command, shell),
        )
        // A pre-restore snapshot can be put back too.
        assertEquals(
            "restore 'peanuts' '2026-12-09_224045-prerestore'",
            SaveScriptCommands.restore("peanuts", "2026-12-09_224045-prerestore")?.args,
        )
    }

    @Test
    fun `ids SaveScript refuses, or the root shell could misread, build no command`() {
        val bad = listOf("", ".", "..", "-rf", "--help", "a b", "a;b", "a/b", "../dolphin", "\$(reboot)", "`id`", "it's", "a\nb", "a|b", "ü")
        bad.forEach { id ->
            assertNull("emulator '$id'", SaveScriptCommands.restore(id, "2026-12-09_222144"))
            assertNull("snapshot '$id'", SaveScriptCommands.restore("dolphin", id))
        }
        assertNull(SaveScriptCommands.RESTORE.withValues(emptyList()))
    }

    @Test
    fun `the profile's restore and list make the snapshots capability, and validate`() {
        val spec = profile.snapshots!!
        assertEquals(SaveScriptCommands.LIST, profile.snapshotsListCommand(spec))
        assertEquals(SaveScriptCommands.RESTORE, profile.restoreCommand(spec))
        assertEquals("DEST", spec.destKey)
        assertEquals("/sdcard/SaveBackups", spec.defaultDest)
        assertTrue(profile.capabilities.snapshots)
        assertEquals(emptyList<String>(), ProfileValidator.problems(profile))
    }

    @Test
    fun `a snapshots spec without its restore command is a problem and no capability`() {
        val broken = profile.copy(commands = profile.commands - SaveScriptCommands.RESTORE)
        assertFalse(broken.capabilities.snapshots)
        assertTrue(ProfileValidator.problems(broken).any { "restore command 'RESTORE'" in it })
        val badFolder = profile.copy(snapshots = profile.snapshots!!.copy(defaultDest = "SaveBackups/../x"))
        assertTrue(ProfileValidator.problems(badFolder).any { "snapshots folder" in it })
    }

    @Test
    fun `restore is never a button`() {
        assertFalse(CommandPlacement.active(profile, autostartOn = false).any { it.kind == CommandKind.RESTORE })
        assertFalse(CommandPlacement.panel(profile).any { it.kind == CommandKind.RESTORE })
    }
}
