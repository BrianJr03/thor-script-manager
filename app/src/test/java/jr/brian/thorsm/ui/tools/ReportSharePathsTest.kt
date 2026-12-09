package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ProfileRegistry
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Every script's report must sit under a folder that res/xml/file_paths.xml exposes, or FileProvider refuses to share
 * it. Checked with FileProvider's own rule: the path relative to shared storage is a root or under one, compared
 * case-sensitively.
 */
class ReportSharePathsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val exposedRoots: List<String> = run {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(PATHS_XML))
        val nodes = doc.getElementsByTagName(EXTERNAL_PATH)
        (0 until nodes.length).map { (nodes.item(it) as Element).getAttribute(PATH_ATTR).trimEnd('/') }
    }

    private fun shareable(file: File, storage: File): Boolean {
        val path = file.relativeTo(storage).invariantSeparatorsPath
        return exposedRoots.any { path == it || path.startsWith("$it/") }
    }

    @Test
    fun `every built-in script's report can be shared`() {
        ProfileRegistry.BUILT_IN.forEach { profile ->
            val reportFile = profile.reportFile ?: return@forEach
            val storage = tmp.newFolder(profile.id)
            val folders = VersionFolders(Dispatchers.Unconfined, profile) { File(storage, DOWNLOAD) }
            val report = File(folders.folder(VERSION), reportFile)
            assertTrue(report.path, shareable(report, storage))
        }
    }

    @Test
    fun `a report in an install folder stored under another case can be shared`() {
        val storage = tmp.newFolder()
        File(storage, "$DOWNLOAD/$UPPER_CASE_ROOT").mkdirs()
        val folders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile) { File(storage, DOWNLOAD) }
        assertEquals(UPPER_CASE_ROOT, folders.root.name)
        listOf(VERSION, VersionFolders.LEGACY_FOLDER).forEach { name ->
            val report = File(folders.folder(name), requireNotNull(AynRamScriptProfile.reportFile))
            assertTrue(report.path, shareable(report, storage))
        }
    }

    private companion object {
        const val PATHS_XML = "src/main/res/xml/file_paths.xml"
        const val EXTERNAL_PATH = "external-path"
        const val PATH_ATTR = "path"
        const val DOWNLOAD = "Download"
        const val UPPER_CASE_ROOT = "AYNRAMSCRIPT"
        const val VERSION = "8.4-16gb"
    }
}
