package jr.brian.thorsm.data.install

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A version folder's size, as the offer to remove previous versions shows it. */
class VersionFolderSizeTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `counts every file in the folder and its subfolders, and a missing folder is 0`() = runBlocking<Unit> {
        val download = tmp.newFolder("Download")
        val folders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { download }
        val dir = folders.folder("8.5-16gb").apply { mkdirs() }
        File(dir, "start.sh").writeBytes(ByteArray(1_000))
        File(dir, "lib").mkdirs()
        File(dir, "lib/control.sh").writeBytes(ByteArray(234))
        assertEquals(1_234L, folders.sizeOf("8.5-16gb"))
        assertEquals(0L, folders.sizeOf("8.4-auto"))
    }
}
