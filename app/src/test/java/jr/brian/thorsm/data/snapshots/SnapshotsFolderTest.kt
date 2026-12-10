package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

/** Where the snapshots are: savescript.conf's DEST, read the way SaveScript's load_conf reads it. */
class SnapshotsFolderTest {
    private val spec = SaveScriptProfile.snapshots!!

    @Test
    fun `no DEST, or an empty one, is the default`() {
        assertEquals("/sdcard/SaveBackups", SnapshotsFolder.of(null, spec))
        assertEquals("/sdcard/SaveBackups", SnapshotsFolder.of("KEEP=10\n", spec))
        assertEquals("/sdcard/SaveBackups", SnapshotsFolder.of("DEST=\n", spec))
        assertEquals("/sdcard/SaveBackups", SnapshotsFolder.of("#DEST=/storage/3A0D-5000/SaveBackups\n", spec))
    }

    @Test
    fun `DEST is unquoted, the last line wins, and trailing slashes go`() {
        assertEquals("/storage/3A0D-5000/SaveBackups", SnapshotsFolder.of("DEST=\"/storage/3A0D-5000/SaveBackups/\"\n", spec))
        assertEquals("/sdcard/My Backups", SnapshotsFolder.of("DEST=/sdcard/Old\nDEST='/sdcard/My Backups//'\n", spec))
        assertEquals("/sdcard/Backups", SnapshotsFolder.of("DEST=/sdcard/Backups   # on the card\n", spec))
        assertEquals("/", SnapshotsFolder.of("DEST=/\n", spec))
    }

    @Test
    fun `a folder ThorSM can't look in safely is none`() {
        listOf("DEST=SaveBackups", "DEST=/sdcard/../data", "DEST=/sdcard/Save\u0007Backups", "DEST=~/SaveBackups").forEach {
            assertNull(it, SnapshotsFolder.of(it, spec))
        }
    }

    @Test
    fun `each snapshot's header sits in its emulator's folder, as the app reaches it`() {
        val snapshot = Snapshot("dolphin", "2026-12-09_222144", 1, 1, 1, null, states = false)
        assertEquals(File("/sdcard/SaveBackups/dolphin/2026-12-09_222144.meta"), SnapshotsFolder.metaFile("/sdcard/SaveBackups", snapshot))
        assertEquals(
            File("/storage/emulated/0/SaveBackups/dolphin/2026-12-09_222144.meta"),
            SnapshotsFolder.metaFile("/data/media/0/SaveBackups", snapshot),
        )
        assertThrows(IllegalArgumentException::class.java) {
            SnapshotsFolder.metaFile("/sdcard/SaveBackups", snapshot.copy(id = "../../x"))
        }
    }
}
