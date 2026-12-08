package jr.brian.thorsm.data.code

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ShellExplainerTest {
    private val explainer = ShellExplainer()

    /** A script file from the real 8.3 release zip in the test resources. */
    private fun script(name: String): String {
        val zip = File(requireNotNull(javaClass.classLoader?.getResource("zips/AynRamScript-8.3-auto.zip")).toURI())
        return ZipFile(zip).use { z -> z.getInputStream(z.getEntry("AYNRAMSCRIPT/$name")).bufferedReader().readText() }
    }

    private fun ids(texts: List<UiText>): List<Int> = texts.filterIsInstance<UiText.Res>().map { it.id }

    private fun lineContaining(lines: List<CodeLine>, text: String): CodeLine = lines.first { text in it.code }

    @Test
    fun `every line of every script file gets an explanation`() {
        listOf("dropcache_body.sh", "dropcache_ctl.sh", "dropcache_tuning.sh", "dropcache_run_plus.sh", "dropcache.conf.example").forEach { name ->
            val text = script(name)
            val lines = explainer.explain(text)
            assertEquals(name, text.trimEnd('\n').lines().size, lines.size)
            lines.forEach { assertTrue("$name:${it.number} '${it.code}'", it.explanation.isNotEmpty()) }
        }
    }

    @Test
    fun `body functions are found with their ranges`() {
        val lines = explainer.explain(script("dropcache_body.sh"))
        val names = lines.mapNotNull { it.function }.distinct()
        listOf("read_memory", "decide", "drop_cache", "online_parked_blocks", "restore_now", "take_lock", "main").forEach {
            assertTrue(it, it in names)
        }
        val inDecide = lineContaining(lines, "why=floor")
        assertEquals("decide", inDecide.function)
        assertEquals(R.string.code_ctx_known, (inDecide.context as UiText.Res).id)
    }

    @Test
    fun `the drop line explains drop_caches`() {
        val drop = lineContaining(explainer.explain(script("dropcache_body.sh")), "dropnow() {")
        assertEquals(R.string.code_function_one_line_known, ids(drop.explanation).first())
        assertTrue(R.string.code_dom_drop_caches in ids(drop.explanation))
    }

    @Test
    fun `plus block switching is explained`() {
        val lines = explainer.explain(script("dropcache_body.sh"))
        assertTrue(R.string.code_dom_online_kernel in ids(lineContaining(lines, "echo online_kernel >").explanation))
        assertTrue(R.string.code_dom_valid_zones in ids(lineContaining(lines, "valid_zones\" ] && read").explanation))
    }

    @Test
    fun `known settings in the tuning file`() {
        val high = lineContaining(explainer.explain(script("dropcache_tuning.sh")), "HIGH_KB=")
        val first = high.explanation.first() as UiText.Res
        assertEquals(R.string.code_assign_known, first.id)
        assertEquals("HIGH_KB", first.args.first())
        assertTrue(R.string.code_author_note in ids(high.explanation))
    }

    @Test
    fun `ctl boot handling`() {
        val lines = explainer.explain(script("dropcache_ctl.sh"))
        val add = lineContaining(lines, "add_boot_line() {")
        assertEquals(R.string.code_function_known, ids(add.explanation).first())
        assertTrue(R.string.code_dom_boot in ids(lineContaining(lines, "BOOTF=/data/boot_start.sh").explanation))
    }

    @Test
    fun `comments, blank lines and the shebang`() {
        val lines = explainer.explain("#!/system/bin/sh\n\n# hello\n# ---- 3. Reading the system ---\n")
        assertEquals(listOf(R.string.code_shebang, R.string.code_blank, R.string.code_comment, R.string.code_section), lines.map { ids(it.explanation).first() })
    }

    @Test
    fun `comment split ignores parameter expansion and quotes`() {
        assertEquals("text=\${text%\"\$cr\"}" to "file saved on Windows", explainer.splitComment("text=\${text%\"\$cr\"}   # file saved on Windows"))
        assertEquals("echo \"a # b\"" to null, explainer.splitComment("echo \"a # b\""))
        assertEquals("n=\${block##*/memory}" to null, explainer.splitComment("n=\${block##*/memory}"))
    }

    @Test
    fun `function doc comment is used for unknown functions`() {
        val lines = explainer.explain("# Does the thing.\nthing() {\n  echo hi\n}\n")
        val ctx = lines[2].context as UiText.Res
        assertEquals(R.string.code_ctx_doc, ctx.id)
        assertEquals(UiText.Raw("Does the thing."), ctx.args[1])
        assertEquals(R.string.code_function_end, ids(lines[3].explanation).first())
        assertNull(lines[0].function)
    }
}
