package jr.brian.thorsm.data.snapshots

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Where ThorSM looks for files to import, and how it names an export's path for sharing. */
class ExportFilesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `export files in SaveScript-export and Download, newest first, with shell paths`() {
        val download = tmp.newFolder("Download")
        val exports = File(download, "SaveScript-export").apply { mkdirs() }
        File(exports, "dolphin_2026-12-09_222144.savescript.tar").apply { writeText("aa") }.setLastModified(1_000_000)
        File(download, "eden_2026-12-10_100000.savescript.tar").apply { writeText("b") }.setLastModified(2_000_000)
        File(download, "notes.txt").writeText("x")
        File(download, "nested").mkdirs()
        File(download, "nested/ppsspp_2026-12-01_120000.savescript.tar").writeText("c")
        File(exports, "folder.savescript.tar").mkdirs()

        val files = ExportFiles.list(download, "/sdcard/Download")
        assertEquals(
            listOf(
                ImportFile("eden_2026-12-10_100000.savescript.tar", "/sdcard/Download/eden_2026-12-10_100000.savescript.tar", 1, 2_000_000, false),
                ImportFile(
                    "dolphin_2026-12-09_222144.savescript.tar",
                    "/sdcard/Download/SaveScript-export/dolphin_2026-12-09_222144.savescript.tar", 2, 1_000_000, true,
                ),
            ),
            files,
        )
    }

    @Test
    fun `no Download folder lists nothing`() {
        assertEquals(emptyList<ImportFile>(), ExportFiles.list(File(tmp.root, "missing"), "/sdcard/Download"))
    }

    @Test
    fun `an export's path maps into the app's Download folder, never out of it`() {
        val download = File("/storage/emulated/0/Download")
        val expected = File(download, "SaveScript-export/x.savescript.tar")
        listOf("/sdcard/Download/", "/storage/emulated/0/Download/", "/data/media/0/Download/").forEach { prefix ->
            assertEquals(prefix, expected, ExportFiles.appFile("${prefix}SaveScript-export/x.savescript.tar", download, "/sdcard/Download"))
        }
        assertNull(ExportFiles.appFile("/sdcard/Download/../Android/x.savescript.tar", download, "/sdcard/Download"))
        assertNull(ExportFiles.appFile("/data/local/tmp/x.savescript.tar", download, "/sdcard/Download"))
        assertNull(ExportFiles.appFile("/sdcard/Download/", download, "/sdcard/Download"))
    }

    @Test
    fun `a copied file keeps its name, or gets a unique one before the suffix`() {
        val name = "dolphin_2026-12-09_222144.savescript.tar"
        assertEquals(name, ExportFiles.copyName(name, emptySet()))
        assertEquals("dolphin_2026-12-09_222144-2.savescript.tar", ExportFiles.copyName(name, setOf(name)))
        assertEquals(
            "dolphin_2026-12-09_222144-3.savescript.tar",
            ExportFiles.copyName(name, setOf(name, "dolphin_2026-12-09_222144-2.savescript.tar")),
        )
        // Renamed on the way (Drive, a chat app): it always ends in the suffix, so it's listed and can be imported.
        assertEquals("save.savescript.tar", ExportFiles.copyName("save.tar", emptySet()))
        assertEquals("save.savescript.tar", ExportFiles.copyName("save.TAR", emptySet()))
        assertEquals("save-2.savescript.tar", ExportFiles.copyName("save.tar", setOf("save.savescript.tar")))
        assertEquals("dolphin_x.savescript (1).savescript.tar", ExportFiles.copyName("dolphin_x.savescript (1).tar", emptySet()))
        assertEquals("backup.savescript.tar", ExportFiles.copyName("backup", emptySet()))
        assertEquals("notes.txt.savescript.tar", ExportFiles.copyName("notes.txt", emptySet()))
        assertEquals("evilname.savescript.tar", ExportFiles.copyName("../evil/name.savescript.tar", emptySet()))
        assertEquals("ab.savescript.tar", ExportFiles.copyName("a\tb.savescript.tar", emptySet()))
        assertEquals("ab.savescript.tar", ExportFiles.copyName("a\nb.savescript.tar", emptySet()))
        listOf("save.tar", "x", "a.savescript.tar", null).forEach { assertTrue(ExportFiles.copyName(it, emptySet()).endsWith(EXPORT_SUFFIX)) }
        assertEquals("imported.savescript.tar", ExportFiles.copyName(null, emptySet()))
        assertEquals("imported.savescript.tar", ExportFiles.copyName("  ", emptySet()))
    }

    @Test
    fun `a picked file's path is named as the shell names internal storage`() {
        assertEquals("/sdcard/Download/x.savescript.tar", ExportFiles.shellPath("/storage/emulated/0/Download/x.savescript.tar", "/sdcard/Download"))
        assertEquals("/sdcard/Saves/x.savescript.tar", ExportFiles.shellPath("/sdcard/Saves/x.savescript.tar", "/sdcard/Download"))
        assertNull(ExportFiles.shellPath("/storage/1234-ABCD/x.savescript.tar", "/sdcard/Download"))
        assertNull(ExportFiles.shellPath("/storage/emulated/0/../x.savescript.tar", "/sdcard/Download"))
    }
}
