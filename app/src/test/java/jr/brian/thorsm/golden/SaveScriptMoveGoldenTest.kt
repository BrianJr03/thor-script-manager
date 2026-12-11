package jr.brian.thorsm.golden

import jr.brian.thorsm.data.snapshots.CopyFileAction
import jr.brian.thorsm.data.snapshots.CopyPlan
import jr.brian.thorsm.data.snapshots.CopyPlanParser
import jr.brian.thorsm.data.snapshots.CopyRequest
import jr.brian.thorsm.data.snapshots.CopyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * savescript_move.txt as SaveScript's `move` writes it (save-script #75's test harness, GTA IV from GameHub Lite to
 * GameNative as in the 2026-12-10 hand test), parsed and pinned to checked-in snapshots.
 */
class SaveScriptMoveGoldenTest {
    private val gta4 = "virtual_containers/local_ed496096-b57b-4b7a-bdc6-4fb9733c59a6:AppData/Roaming/Goldberg SocialClub Emu Saves/GTA IV"
    private val request = CopyRequest("gamehub_lite", "2026-12-10_203820", gta4, "gamenative", "xuser-CUSTOM_GAME_1926969960")

    @Test
    fun `every move file reads the same as last time`() {
        listOf("plan_gta4", "plan_profile_mismatch", "plan_balatro_cloud", "containers", "refused", "done", "failed", "plan_same").forEach { name ->
            Golden.check("$DIR/$name.golden", describe(parse(name)))
        }
    }

    @Test
    fun `the GTA IV plan lists new slots, an overwrite and what it keeps`() {
        val plan = parse("plan_gta4")
        assertEquals(CopyState.PLAN, plan.state)
        assertTrue(plan.isFor(request))
        assertFalse(plan.isFor(request.copy(targetContainer = "xuser-STEAM_2379780")))
        assertTrue(plan.canCopy)
        assertEquals(5, plan.totalFiles)
        assertEquals(4135L, plan.bytes)
        assertEquals(listOf("0F74F4C4/ControlMap.dat"), plan.kept.map { it.path })
        assertEquals(1, plan.containers.count { it.hasGame })
    }

    @Test
    fun `a same file is never target newer, an overwrite with a newer target is`() {
        val files = parse("plan_same").files.associateBy { it.path }
        // From the Thor: same bytes, the target's time newer only because an earlier copy touched it.
        val same = files.getValue("0F74F4C4/SGTA412")
        assertEquals(CopyFileAction.SAME, same.action)
        assertFalse(same.targetNewer)
        assertTrue(files.getValue("0F74F4C4/SGTA400").targetNewer)
        assertFalse(files.getValue("0F74F4C4/ProfileSettings").targetNewer)
    }

    @Test
    fun `a containers-only plan answers a request with no container`() {
        val plan = parse("containers")
        assertTrue(plan.isFor(request.copy(targetContainer = null)))
        assertEquals(4, plan.containers.size)
        assertTrue(plan.files.isEmpty())
        assertFalse(plan.canCopy)
    }

    @Test
    fun `done and failed runs say whether a pre-move snapshot was taken`() {
        val done = parse("done")
        assertEquals(CopyState.DONE, done.state)
        assertEquals("2026-12-10_203825-premove", done.preSnapshot)
        assertNull(done.refusal)
        val failed = parse("failed")
        assertEquals(CopyState.FAILED, failed.state)
        assertEquals("failed", failed.refusal?.code)
        assertEquals("2026-12-10_203825-premove", failed.preSnapshot)
    }

    @Test
    fun `not a move file`() {
        assertNull(CopyPlanParser.parse(""))
        assertNull(CopyPlanParser.parse("GAMES\t1\t0.1.5\n"))
        assertNull(CopyPlanParser.parse("MOVE\t1\t0.1.6\tmaybe\n"))
    }

    @Test
    fun `the request file is tab separated, and refuses values it can't carry`() {
        assertEquals(
            "SRC\tgamehub_lite\t2026-12-10_203820\t$gta4\nDST\tgamenative\txuser-CUSTOM_GAME_1926969960\n",
            request.requestText(),
        )
        assertEquals(
            "SRC\tgamehub_lite\t2026-12-10_203820\t$gta4\nDST\tgamenative\t-\nPROFILE\t0F74F4C4\t638303EC\n",
            request.copy(targetContainer = null, profile = "0F74F4C4" to "638303EC").requestText(),
        )
        assertNull(request.copy(key = "a\tb:c").requestText())
        assertNull(request.copy(targetContainer = "x\ny").requestText())
    }

    private fun parse(name: String): CopyPlan = requireNotNull(CopyPlanParser.parse(File("$INPUT/$name.txt").readText())) { name }

    private fun describe(plan: CopyPlan): String = buildString {
        appendLine("state=${plan.state.word} source=${plan.source} target=${plan.target}")
        plan.containers.forEach { appendLine("container ${it.id} hasGame=${it.hasGame} user=${it.wineUser}") }
        plan.sourceFolders.forEach { appendLine("source folder ${it.name} profile=${it.profileLike}") }
        plan.targetFolders.forEach { appendLine("target folder ${it.name} profile=${it.profileLike}") }
        plan.profile?.let { appendLine("profile ${it.first} -> ${it.second}") }
        plan.files.forEach {
            appendLine("file ${it.action.word} ${it.path} ${it.bytes} ${it.mtime} target=${it.targetBytes}/${it.targetMtime} targetNewer=${it.targetNewer}")
        }
        plan.kept.forEach { appendLine("kept ${it.path} ${it.bytes} ${it.mtime}") }
        plan.warnings.forEach { appendLine("warning $it") }
        plan.refusal?.let { appendLine("refusal ${it.code}: ${it.message}") }
        appendLine("pre=${plan.preSnapshot} files=${plan.totalFiles} bytes=${plan.totalBytes} canCopy=${plan.canCopy}")
    }

    private companion object {
        const val DIR = "savescript/move"
        const val INPUT = "src/test/resources/golden/$DIR"
    }
}
