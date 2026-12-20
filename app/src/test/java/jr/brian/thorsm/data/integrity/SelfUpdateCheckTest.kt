package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.install.FolderLock
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.install.ZipInstall
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.root.LockingFakeRoot
import jr.brian.thorsm.data.script.ReleasePackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** An AynRamScript update made from its own menu, checked against the official release before ThorSM runs it. */
class SelfUpdateCheckTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var download: File
    private lateinit var records: File
    private lateinit var staging: File
    private lateinit var folders: VersionFolders
    private lateinit var hashes: VersionHashes
    private val unpacker = FakeUnpacker()

    @Before
    fun setUp() {
        download = tmp.newFolder("Download")
        records = tmp.newFolder("records")
        staging = tmp.newFolder("staging")
        folders = VersionFolders(Dispatchers.Unconfined, AynRamScriptProfile, VersionLabels(records)::read) { download }
        hashes = VersionHashes(folders, records, Dispatchers.Unconfined)
    }

    private fun check(lock: FolderLock? = null) = SelfUpdateCheck(folders, hashes, unpacker, staging, Dispatchers.Unconfined, lock)

    /** 9.4's update relocks a locked folder; the launchers ThorSM points at it again can't be written until it unlocks. */
    @Test
    fun `an accepted update in a locked folder unlocks it before the launchers are written`() = runBlocking<Unit> {
        val root = LockingFakeRoot()
        try {
            install(AUTO_94, release("9.4"))
            selfUpdate(AUTO_94, release("9.5"))
            root.lock(dir(AUTO_94), "/sdcard/Download/AynRamScript/$AUTO_94")
            assumeFalse(runCatching { File(dir(AUTO_94), "probe").createNewFile() }.getOrDefault(false))
            val lock = FolderLock(requireNotNull(AynRamScriptProfile.lock), root, folders, Dispatchers.Unconfined)

            root.unlockWorks = false
            val gate = ScriptFileGate(AynRamScriptProfile, hashes, { TrustAnswer.CANCEL }, check(lock)) { it }
            val closed = gate.check(AUTO_94, interactive = true) as GateResult.Closed
            assertEquals(UiText.Res(R.string.error_folder_locked, listOf("AynRamScript")), closed.message)
            assertNull("not remembered as rejected, so the next command tries again", hashes.rejectedList(AUTO_94))

            root.unlockWorks = true
            assertEquals(SelfUpdateResult.Accepted("9.4", "9.5"), check(lock).check(AUTO_94))
            assertEquals(List(2) { "sh '/sdcard/Download/AynRamScript/$AUTO_94/dropcache_ctl.sh' unlock" }, root.commands)
            val runPlus = File(dir(AUTO_94), "dropcache_run_plus.sh").readText()
            assertTrue(runPlus, runPlus.contains("'/sdcard/Download/AynRamScript/$AUTO_94/dropcache_ctl.sh' start plus"))
            assertEquals(FolderCheck.Match, hashes.check(AUTO_94))
        } finally {
            root.release()
        }
    }

    private fun dir(folder: String) = File(download, "AynRamScript/$folder")

    /** Installs [files] into [folder] as ThorSM does: launchers pointed at the folder, then recorded. */
    private fun install(folder: String, files: Map<String, String>) = runBlocking {
        val dir = dir(folder).apply { mkdirs() }
        files.forEach { (name, text) -> File(dir, name).writeText(text) }
        File(dir, "dropcache.conf").writeText("APPS=com.example\n")
        ZipInstall.rewriteLaunchers(dir, "${folders.shellPath(folder)}/dropcache_ctl.sh", AynRamScriptProfile)
        hashes.recordNow(folder).getOrThrow()
    }

    /** What `dropcache_ctl.sh update` does: every listed file and the list itself replace the folder's. */
    private fun selfUpdate(folder: String, files: Map<String, String>) {
        files.forEach { (name, text) -> File(dir(folder), name).writeText(text) }
    }

    @Test
    fun `an update that matches the release is accepted and shown as the new version`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        assertTrue(hashes.check(AUTO_91) is FolderCheck.Changed)

        assertEquals(SelfUpdateResult.Accepted("9.1", "9.2"), check().check(AUTO_91))
        assertEquals(listOf("9.2" to "auto"), unpacker.calls)
        assertEquals(FolderCheck.Match, hashes.check(AUTO_91))
        assertEquals("9.2", hashes.label(AUTO_91))
        val shown = folders.scan().single()
        assertEquals(AUTO_91, shown.folderName)
        assertEquals("9.2", shown.tag)
        assertEquals("9.1", shown.updatedFrom)
        assertEquals("9.2-auto", shown.releaseName)
        // The launchers point at this folder again, not at whichever dropcache_ctl.sh changed last.
        val runPlus = File(dir(AUTO_91), "dropcache_run_plus.sh").readText()
        assertTrue(runPlus, runPlus.contains("'/sdcard/Download/AynRamScript/$AUTO_91/dropcache_ctl.sh' start plus"))
        assertEquals("APPS=com.example\n", File(dir(AUTO_91), "dropcache.conf").readText())
        assertTrue(staging.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `a file that doesn't match the release keeps the folder blocked`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        File(dir(AUTO_91), "dropcache_body.sh").appendText("reboot\n")

        val result = check().check(AUTO_91)
        assertTrue(result.toString(), result is SelfUpdateResult.Rejected && result.why.contains("dropcache_body.sh"))
        assertTrue(hashes.check(AUTO_91) is FolderCheck.Changed)
        assertNull(hashes.label(AUTO_91))
        assertEquals("9.1", folders.scan().single().tag)
    }

    @Test
    fun `an extra file the release doesn't have keeps the folder blocked`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        File(dir(AUTO_91), "zz_extra.sh").writeText("reboot\n")

        val result = check().check(AUTO_91)
        assertTrue(result.toString(), result is SelfUpdateResult.Rejected && result.why.contains("zz_extra.sh"))
        assertTrue(hashes.check(AUTO_91) is FolderCheck.Changed)
    }

    @Test
    fun `a file list that names files it doesn't hold is rejected`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        // A hand-made list in the folder that names 9.2 but whose files are 9.1's.
        File(dir(AUTO_91), LIST).writeText(release("9.2").getValue(LIST))

        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Rejected)
        assertTrue(hashes.check(AUTO_91) is FolderCheck.Changed)
    }

    @Test
    fun `a rejected update isn't fetched again until its list changes, a reinstall or Trust`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        File(dir(AUTO_91), "dropcache_body.sh").appendText("reboot\n")

        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Rejected)
        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Rejected)
        assertEquals("the same list goes to GitHub once", 1, unpacker.calls.size)

        // A new list is checked again, and this time matches.
        selfUpdate(AUTO_91, release("9.3"))
        assertEquals(SelfUpdateResult.Accepted("9.1", "9.3"), check().check(AUTO_91))
        assertEquals(2, unpacker.calls.size)
        assertNull(hashes.rejectedList(AUTO_91))

        // Trust (or a reinstall) forgets a rejection too.
        selfUpdate(AUTO_91, release("9.4"))
        File(dir(AUTO_91), "dropcache_body.sh").appendText("reboot\n")
        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Rejected)
        hashes.recordNow(AUTO_91).getOrThrow()
        assertNull(hashes.rejectedList(AUTO_91))
    }

    @Test
    fun `GitHub out of reach isn't remembered, so the next command tries again`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        unpacker.offline = true
        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Unreachable)
        assertNull(hashes.rejectedList(AUTO_91))

        unpacker.offline = false
        assertEquals(SelfUpdateResult.Accepted("9.1", "9.2"), check().check(AUTO_91))
        assertEquals(2, unpacker.calls.size)
    }

    @Test
    fun `GitHub out of reach keeps the folder blocked and says so`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        unpacker.offline = true

        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Unreachable)
        assertTrue(hashes.check(AUTO_91) is FolderCheck.Changed)
        assertNull(hashes.label(AUTO_91))
    }

    @Test
    fun `a release GitHub doesn't have keeps the folder blocked`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        unpacker.missing += "9.2" to "auto"

        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Rejected)
        assertTrue(hashes.check(AUTO_91) is FolderCheck.Changed)
    }

    @Test
    fun `a list for another package is rejected without asking GitHub`() = runBlocking<Unit> {
        install(GB16_91, release("9.1", pkg = "16gb"))
        selfUpdate(GB16_91, release("9.2", pkg = "auto"))

        val result = check().check(GB16_91)
        assertTrue(result.toString(), result is SelfUpdateResult.Rejected && result.why.contains("auto"))
        assertEquals(emptyList<Pair<String, String>>(), unpacker.calls)
    }

    @Test
    fun `a list that names the same or an older version is rejected without asking GitHub`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.0"))
        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Rejected)

        File(dir(AUTO_91), LIST).writeText(release("9.1").getValue(LIST))
        File(dir(AUTO_91), "dropcache_body.sh").appendText("reboot\n")
        assertTrue(check().check(AUTO_91) is SelfUpdateResult.Rejected)
        assertEquals(emptyList<Pair<String, String>>(), unpacker.calls)
    }

    @Test
    fun `updating a folder that isn't active leaves the other folders as they were`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        install(GB16_91, release("9.1", pkg = "16gb"))
        // dropcache_update.sh ran the dropcache_ctl.sh that changed last: the 16gb folder, not the active auto one.
        selfUpdate(GB16_91, release("9.2", pkg = "16gb"))

        assertEquals(FolderCheck.Match, hashes.check(AUTO_91))
        assertEquals(SelfUpdateResult.Accepted("9.1", "9.2"), check().check(GB16_91))
        assertEquals(FolderCheck.Match, hashes.check(GB16_91))
        assertEquals(FolderCheck.Match, hashes.check(AUTO_91))
        assertNull(hashes.label(AUTO_91))
        val byFolder = folders.scan().associateBy { it.folderName }
        assertEquals("9.1", byFolder.getValue(AUTO_91).tag)
        assertNull(byFolder.getValue(AUTO_91).updatedFrom)
        assertEquals("9.2", byFolder.getValue(GB16_91).tag)
    }

    @Test
    fun `a second update starts from the version the folder holds now, and a reinstall clears it`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        assertEquals(SelfUpdateResult.Accepted("9.1", "9.2"), check().check(AUTO_91))
        selfUpdate(AUTO_91, release("9.3"))
        assertEquals(SelfUpdateResult.Accepted("9.2", "9.3"), check().check(AUTO_91))
        assertEquals("9.3", folders.scan().single().tag)

        hashes.recordNow(AUTO_91).getOrThrow()
        assertNull(hashes.label(AUTO_91))
        assertEquals("9.1", folders.scan().single().tag)
    }

    @Test
    fun `the gate runs an accepted update and tells the user, and says when GitHub is out of reach`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        val gate = ScriptFileGate(AynRamScriptProfile, hashes, { TrustAnswer.CANCEL }, check()) { it }

        unpacker.offline = true
        val offline = gate.check(AUTO_91, interactive = true) as GateResult.Closed
        assertEquals(UiText.Res(R.string.error_files_changed_offline), offline.message)
        assertTrue(offline.banner)

        unpacker.offline = false
        assertEquals(
            GateResult.Updated(UiText.Res(R.string.notice_self_updated, listOf("AynRamScript", "9.1", "9.2"))),
            gate.check(AUTO_91, interactive = true),
        )
        // Once: the files match their record now.
        assertEquals(GateResult.Open, gate.check(AUTO_91, interactive = true))
    }

    @Test
    fun `the gate keeps a rejected update blocked as before`() = runBlocking<Unit> {
        install(AUTO_91, release("9.1"))
        selfUpdate(AUTO_91, release("9.2"))
        File(dir(AUTO_91), "dropcache_ctl.sh").appendText("reboot\n")
        val gate = ScriptFileGate(AynRamScriptProfile, hashes, { TrustAnswer.CANCEL }, check()) { it }

        val closed = gate.check(AUTO_91, interactive = true) as GateResult.Closed
        assertEquals(UiText.Res(R.string.error_files_changed), closed.message)
        assertTrue(closed.why, closed.why.contains("not an official update"))
    }

    /** The release's files for [pkg] at [version], with their file list, as its zip unpacks. */
    private fun release(version: String, pkg: String = "auto"): Map<String, String> {
        val files = sortedMapOf(
            "README.txt" to "AynRamScript $version\n",
            "dropcache_body.sh" to "VERSION=$version\nNOTIFY=on\n",
            "dropcache_ctl.sh" to "# ctl $version\n" + if (version.toDouble() >= LOCK_SINCE) "LOCKF=\$DIR/dropcache.locked\n" else "",
            "dropcache_tuning.sh" to "TUNING=$pkg\n",
            "dropcache_run_plus.sh" to launcher("start plus"),
            "dropcache_update.sh" to launcher("update"),
        )
        val list = "# AynRamScript files, package $pkg, version $version\n" +
            files.entries.joinToString("") { (name, text) -> "${sha256(text)}  $name\n" }
        return files + (LIST to list)
    }

    private fun launcher(args: String) =
        "# AYNRAMSCRIPT: $args\nsh \"\$(find /sdcard/ -name dropcache_ctl.sh -exec ls -t {} + | head -n 1)\" $args > /dev/null 2>&1 &\n"

    private fun sha256(text: String): String =
        tmp.newFile().apply { writeText(text) }.let(FolderHashes::sha256)

    /** GitHub's releases: the files of each (version, package), or out of reach when [offline]. */
    private inner class FakeUnpacker : ReleaseUnpacker {
        var offline = false
        val calls = mutableListOf<Pair<String, String>>()
        val missing = mutableSetOf<Pair<String, String>>()

        override suspend fun unpack(tag: String, pkg: ReleasePackage, target: File): ReleaseFetch {
            val key = tag to pkg.key.orEmpty()
            calls += key
            if (offline) return ReleaseFetch.Unreachable("no network")
            if (key in missing) return ReleaseFetch.Missing("no release $tag")
            target.mkdirs()
            release(tag, key.second).forEach { (name, text) -> File(target, name).writeText(text) }
            return ReleaseFetch.Unpacked
        }
    }

    private companion object {
        const val AUTO_91 = "9.1-auto"
        const val AUTO_94 = "9.4-auto"
        const val LOCK_SINCE = 9.4
        const val GB16_91 = "9.1-16gb"
        const val LIST = "dropcache_files.txt"
    }
}
