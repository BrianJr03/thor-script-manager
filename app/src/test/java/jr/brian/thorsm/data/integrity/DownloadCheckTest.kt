package jr.brian.thorsm.data.integrity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadCheckTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `a download with the SHA-256 GitHub lists passes, in any case`() {
        val zip = tmp.newFile("SaveScript.zip").apply { writeText("abc") }
        DownloadCheck.verify(zip, FolderHashesTest.ABC_SHA256)
        DownloadCheck.verify(zip, FolderHashesTest.ABC_SHA256.uppercase())
    }

    @Test
    fun `a download that doesn't match is refused`() {
        val zip = tmp.newFile("SaveScript.zip").apply { writeText("abd") }
        val e = assertThrows(DownloadMismatchException::class.java) { DownloadCheck.verify(zip, FolderHashesTest.ABC_SHA256) }
        assertEquals("SaveScript.zip", e.assetName)
    }
}
