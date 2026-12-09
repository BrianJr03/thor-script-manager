package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.SaveScriptProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The check every command makes before the root shell runs a version's files. */
class ScriptFileGateTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var hashes: VersionHashes
    private val asked = mutableListOf<TrustRequest>()

    @Before
    fun setUp() {
        val download = tmp.newFolder("Download")
        val folders = VersionFolders(Dispatchers.Unconfined, SaveScriptProfile) { download }
        hashes = VersionHashes(folders, tmp.newFolder("records"), Dispatchers.Unconfined)
        dir = File(download, "SaveScript/$VERSION").apply { mkdirs() }
        File(dir, "savescript_ctl.sh").writeText("VERSION=0.1.3\n")
        File(dir, "savescript_report.sh").writeText("sh '$PATH/savescript_ctl.sh' report\n")
    }

    private fun gate(answer: TrustAnswer = TrustAnswer.CANCEL) =
        ScriptFileGate(SaveScriptProfile, hashes, { request -> asked += request; answer }) { "/sdcard/Download/SaveScript/$it" }

    @Test
    fun `installed files that still match run without a question`() = runBlocking<Unit> {
        hashes.recordNow(VERSION)
        assertEquals(GateResult.Open, gate().check(VERSION, interactive = true))
        assertEquals(emptyList<TrustRequest>(), asked)
    }

    @Test
    fun `an extra file blocks the command, with no way to trust it`() = runBlocking<Unit> {
        hashes.recordNow(VERSION)
        File(dir, "zz_test.txt").writeText("test\n")
        val result = gate(TrustAnswer.TRUST).check(VERSION, interactive = true) as GateResult.Closed
        assertEquals(UiText.Res(R.string.error_files_changed), result.message)
        assertTrue(result.banner)
        assertTrue(result.why, result.why.contains("zz_test.txt"))
        assertEquals(emptyList<TrustRequest>(), asked)

        File(dir, "zz_test.txt").delete()
        assertEquals(GateResult.Open, gate().check(VERSION, interactive = true))
    }

    @Test
    fun `a changed script blocks the command in the background too`() = runBlocking<Unit> {
        hashes.recordNow(VERSION)
        File(dir, "savescript_ctl.sh").appendText("reboot\n")
        val result = gate().check(VERSION, interactive = false) as GateResult.Closed
        assertEquals(UiText.Res(R.string.error_files_changed), result.message)
    }

    @Test
    fun `a version with no record asks once, and Trust records it and runs`() = runBlocking<Unit> {
        val gate = gate(TrustAnswer.TRUST)
        assertEquals(GateResult.Open, gate.check(VERSION, interactive = true))
        assertEquals(listOf(TrustRequest("savescript", "SaveScript", VERSION, PATH)), asked)
        assertEquals(FolderCheck.Match, hashes.check(VERSION))
        // Trusted now: no second question.
        assertEquals(GateResult.Open, gate.check(VERSION, interactive = true))
        assertEquals(1, asked.size)
    }

    @Test
    fun `Cancel and Reinstall don't run and record nothing, without a banner`() = runBlocking<Unit> {
        listOf(TrustAnswer.CANCEL, TrustAnswer.REINSTALL).forEach { answer ->
            val result = gate(answer).check(VERSION, interactive = true) as GateResult.Closed
            assertEquals(UiText.Res(R.string.error_files_not_trusted), result.message)
            assertEquals(false, result.banner)
            assertEquals(FolderCheck.Unrecorded, hashes.check(VERSION))
        }
        assertEquals(2, asked.size)
    }

    @Test
    fun `with nobody to ask, a version with no record doesn't run`() = runBlocking<Unit> {
        val result = gate(TrustAnswer.TRUST).check(VERSION, interactive = false) as GateResult.Closed
        assertEquals(UiText.Res(R.string.error_files_untrusted_auto), result.message)
        assertTrue(result.banner)
        assertEquals(emptyList<TrustRequest>(), asked)
        assertEquals(FolderCheck.Unrecorded, hashes.check(VERSION))
    }

    private companion object {
        const val VERSION = "v0.1.3"
        const val PATH = "/sdcard/Download/SaveScript/v0.1.3"
    }
}
