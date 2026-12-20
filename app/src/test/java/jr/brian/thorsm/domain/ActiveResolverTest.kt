package jr.brian.thorsm.domain

import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.script.RuntimeProbe
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.data.script.StatusFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class ActiveResolverTest {
    private val resolver = ActiveResolver(ZoneOffset.UTC)

    private fun version(folder: String, statusAt: LocalDateTime? = null, state: String = "running (pid 1), plus", body: String? = null, tuning: String? = null): InstalledVersion {
        val (tag, pkg) = InstalledVersion.splitFolderName(folder)
        return InstalledVersion(
            folderName = folder, tag = tag, pkg = pkg, shellPath = "/sdcard/Download/AynRamScript/$folder",
            status = statusAt?.let { StatusFile(it, state, false, "") },
            fingerprints = listOf(body, tuning), hasConf = false, installedAtMillis = 0,
        )
    }

    private fun probe(version: String?, tuning: String?, running: Boolean, body: String? = null, tuningMd5: String? = null, folder: String? = null) =
        RuntimeProbe(version, tuning, if (running) 42 else null, running, "plus", false, listOf(body, tuningMd5), folder)

    @Test
    fun `the folder file picks between two copies of one version`() {
        val versions = listOf(
            version("9.4-16gb", t2, body = "b94", tuning = "t16"),
            version("9.4-16gb-copy", t1, body = "b94", tuning = "t16"),
        )
        listOf(
            "/storage/emulated/0/Download/AYNRAMSCRIPT/9.4-16gb-copy/",
            "/data/media/0/Download/aynramscript/9.4-16GB-COPY",
            "/sdcard/Download/AynRamScript/9.4-16gb-copy",
        ).forEach { folder ->
            val state = resolver.resolve(versions, probe("9.4", "16gb", true, "b94", "t16", folder), emptyList())
            assertEquals(folder, "9.4-16gb-copy", state.activeFolder)
            assertEquals(ActiveSource.RUNNING_COPY, state.activeSource)
        }
    }

    @Test
    fun `the folder file counts when the folder's files changed but its version is installed`() {
        val versions = listOf(version("9.4-16gb", t2, body = "b94", tuning = "t16"), version("9.4-auto", t1, body = "edited", tuning = "tauto"))
        val folder = "/sdcard/Download/AynRamScript/9.4-auto"
        assertEquals("9.4-auto", resolver.resolve(versions, probe("9.4", null, true, "b94", "t16", folder), emptyList()).activeFolder)
    }

    @Test
    fun `a folder file for another version is ignored`() {
        // 8.7 and older don't write the file, so it can still name the folder a newer version came from.
        val versions = listOf(version("8.7-16gb", t1, body = "b87", tuning = "t16"), version("9.4-16gb", t2, body = "b94", tuning = "t16"))
        val stale = "/sdcard/Download/AynRamScript/9.4-16gb"
        assertEquals("8.7-16gb", resolver.resolve(versions, probe("8.7", "16gb", true, "b87", "t16", stale), emptyList()).activeFolder)
    }

    @Test
    fun `a folder file outside the versions falls back to the files`() {
        val versions = listOf(version("9.4-16gb", t1, body = "b94", tuning = "t16"), version("9.4-16gb-copy", t2, body = "b94", tuning = "t16"))
        listOf(".", "/sdcard/Download/Other/9.4-16gb", "").forEach { folder ->
            assertEquals(folder, "9.4-16gb-copy", resolver.resolve(versions, probe("9.4", "16gb", true, "b94", "t16", folder), emptyList()).activeFolder)
        }
    }

    private val t1 = LocalDateTime.of(2026, 12, 6, 10, 0)
    private val t2 = LocalDateTime.of(2026, 12, 7, 10, 0)

    @Test
    fun `folder name split`() {
        assertEquals("8.3" to ScriptPackage.GB16, InstalledVersion.splitFolderName("8.3-16gb"))
        assertEquals("8.3-rc1" to ScriptPackage.AUTO, InstalledVersion.splitFolderName("8.3-rc1-auto"))
        assertEquals("junk" to null, InstalledVersion.splitFolderName("junk"))
    }

    @Test
    fun `hash match wins over newer status`() {
        val versions = listOf(
            version("8.2-16gb", t2, body = "b82", tuning = "t16"),
            version("8.3-16gb", t1, body = "b83", tuning = "t16"),
        )
        val state = resolver.resolve(versions, probe("8.3", "16gb", true, "b83", "t16"), emptyList())
        assertEquals("8.3-16gb", state.activeFolder)
        assertEquals(ActiveSource.RUNNING_COPY, state.activeSource)
        assertEquals("8.2-16gb", state.lastRanFolder)
        assertEquals(true, state.running)
        assertEquals(42, state.pid)
    }

    @Test
    fun `version and tuning match without hashes`() {
        val versions = listOf(version("8.3-auto"), version("8.3-16gb"))
        assertEquals("8.3-16gb", resolver.resolve(versions, probe("8.3", "16gb", false), emptyList()).activeFolder)
    }

    @Test
    fun `no root falls back to the latest start`() {
        val versions = listOf(version("8.2-16gb", t1), version("8.3-16gb", t1.minusDays(3)))
        val history = listOf(RunRecord("8.3-16gb", AynRamScriptCommands.START_PLUS, t2.toInstant(ZoneOffset.UTC).toEpochMilli(), viaRoot = false))
        val state = resolver.resolve(versions, null, history)
        assertEquals("8.3-16gb", state.activeFolder)
        assertEquals(ActiveSource.LAST_START, state.activeSource)
        assertEquals(t2, state.lastRanAt)
        assertNull(state.running)
    }

    @Test
    fun `a report does not count as a run`() {
        val versions = listOf(version("8.2-16gb", t2, state = "report written to x"), version("8.3-16gb", t1))
        assertEquals("8.3-16gb", resolver.resolve(versions, null, emptyList()).lastRanFolder)
    }

    @Test
    fun `root with nothing installed means nothing is active`() {
        val state = resolver.resolve(listOf(version("8.3-16gb", t1)), probe(null, null, false), emptyList())
        assertNull(state.activeFolder)
        assertEquals("8.3-16gb", state.lastRanFolder)
    }

    @Test
    fun `mode falls back to the last start in history`() {
        val versions = listOf(version("8.4-auto", t1, state = "report written to x"))
        val history = listOf(RunRecord("8.4-auto", AynRamScriptCommands.START, t2.toInstant(ZoneOffset.UTC).toEpochMilli(), viaRoot = false))
        assertEquals("basic", resolver.resolve(versions, null, history).mode)
    }
}
