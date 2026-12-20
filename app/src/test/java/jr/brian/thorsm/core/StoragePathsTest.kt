package jr.brian.thorsm.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoragePathsTest {
    @Test
    fun `internal storage aliases become sdcard`() {
        assertEquals("/sdcard/Download/A", StoragePaths.normalize("/storage/emulated/0/Download/A/"))
        assertEquals("/sdcard/Download/A", StoragePaths.normalize(" /data/media/0/Download/A\n"))
        assertEquals("/sdcard/Download/A", StoragePaths.normalize("/sdcard/Download/A"))
        assertEquals("/storage/1234-5678/A", StoragePaths.normalize("/storage/1234-5678/A"))
    }

    @Test
    fun `same folder ignores case and alias`() {
        assertTrue(StoragePaths.sameFolder("/data/media/0/Download/AYNRAMSCRIPT/9.4-16gb", "/sdcard/Download/AynRamScript/9.4-16GB"))
        assertFalse(StoragePaths.sameFolder("/sdcard/Download/AynRamScript/9.4-16gb", "/sdcard/Download/AynRamScript/9.4-auto"))
        assertFalse(StoragePaths.sameFolder("/sdcard/Download/AynRamScript", "/sdcard/Download/AynRamScript/9.4-16gb"))
    }
}
