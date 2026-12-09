package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FolderHashesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `every file right in the folder is hashed by name, subfolders aren't`() {
        val dir = tmp.newFolder("v0.1.3")
        File(dir, "savescript_ctl.sh").writeText("abc")
        File(dir, "empty.sh").writeText("")
        File(dir, "8.6-auto").mkdirs()
        File(dir, "8.6-auto/dropcache_ctl.sh").writeText("inside")
        assertEquals(
            mapOf(
                "empty.sh" to EMPTY_SHA256,
                "savescript_ctl.sh" to ABC_SHA256,
            ),
            FolderHashes.of(dir, emptySet()),
        )
        assertEquals(listOf("empty.sh", "savescript_ctl.sh"), FolderHashes.of(dir, emptySet()).keys.toList())
    }

    @Test
    fun `SaveScript leaves out its settings and the files it writes`() {
        val excluded = FolderHashes.excludedNames(SaveScriptProfile)
        listOf(
            "savescript.conf", "savescript_status.txt", "savescript_list.txt", "savescript_report.txt",
            "savescript_games.txt", "savescript_games.txt.tmp", "savescript_log.txt", ".savescript.conf.tmp",
        ).forEach { assertTrue(it, it in excluded) }
        listOf("savescript_ctl.sh", "savescript_games.sh", "savescript.conf.example", "savescript_run.sh").forEach {
            assertFalse(it, it in excluded)
        }
    }

    @Test
    fun `AynRamScript leaves out its settings, status, report, apps list, log and mode`() {
        val excluded = FolderHashes.excludedNames(AynRamScriptProfile)
        listOf(
            "dropcache.conf", "dropcache_status.txt", "dropcache_report.txt", "dropcache_apps.txt", "dropcache.conf.new",
            "dropcache_log.txt", "dropcache.mode", ".dropcache.conf.tmp",
        ).forEach { assertTrue(it, it in excluded) }
        listOf("dropcache_ctl.sh", "dropcache_body.sh", "dropcache_picker.dex", "dropcache.conf.example", "README.txt").forEach {
            assertFalse(it, it in excluded)
        }
    }

    @Test
    fun `excluded files are left out in any case`() {
        val dir = tmp.newFolder("v0.1.3")
        File(dir, "savescript_ctl.sh").writeText("abc")
        File(dir, "savescript.conf").writeText("ENABLED=dolphin")
        File(dir, "SaveScript_Status.txt").writeText("running")
        File(dir, ".savescript.conf.tmp").writeText("half")
        assertEquals(setOf("savescript_ctl.sh"), FolderHashes.of(dir, FolderHashes.excludedNames(SaveScriptProfile)).keys)
    }

    @Test
    fun `the same files match`() {
        val hashes = mapOf("a.sh" to ABC_SHA256, "b.sh" to EMPTY_SHA256)
        assertEquals(FolderCheck.Match, FolderHashes.compare(hashes, hashes.toMap()))
    }

    @Test
    fun `a changed, extra or missing file doesn't match`() {
        val recorded = mapOf("a.sh" to ABC_SHA256, "b.sh" to EMPTY_SHA256)
        assertEquals(
            FolderCheck.Changed(changed = setOf("a.sh"), added = emptySet(), missing = emptySet()),
            FolderHashes.compare(recorded, mapOf("a.sh" to EMPTY_SHA256, "b.sh" to EMPTY_SHA256)),
        )
        assertEquals(
            FolderCheck.Changed(changed = emptySet(), added = setOf("zz_test.txt"), missing = emptySet()),
            FolderHashes.compare(recorded, recorded + ("zz_test.txt" to ABC_SHA256)),
        )
        assertEquals(
            FolderCheck.Changed(changed = emptySet(), added = emptySet(), missing = setOf("b.sh")),
            FolderHashes.compare(recorded, mapOf("a.sh" to ABC_SHA256)),
        )
    }

    @Test
    fun `no record is unrecorded`() {
        assertEquals(FolderCheck.Unrecorded, FolderHashes.compare(null, mapOf("a.sh" to ABC_SHA256)))
    }

    @Test
    fun `a record is sha256sum lines sorted by name, and reads back`() {
        val hashes = mapOf("savescript_run.sh" to EMPTY_SHA256, "README.txt" to ABC_SHA256)
        val text = FolderHashes.encode(hashes)
        assertEquals("$ABC_SHA256  README.txt\n$EMPTY_SHA256  savescript_run.sh\n", text)
        assertEquals(hashes, FolderHashes.decode(text))
        assertEquals(emptyMap<String, String>(), FolderHashes.decode(""))
    }

    @Test
    fun `a record with a line it doesn't write can't be read`() {
        assertNull(FolderHashes.decode("$ABC_SHA256 README.txt\n"))
        assertNull(FolderHashes.decode("abc  README.txt\n"))
        assertNull(FolderHashes.decode("${ABC_SHA256.uppercase()}  README.txt\n"))
        assertNull(FolderHashes.decode("$ABC_SHA256  \n"))
    }

    companion object {
        const val ABC_SHA256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        const val EMPTY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    }
}
