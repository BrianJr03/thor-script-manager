package jr.brian.thorsm.ui.versions

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.domain.InstalledVersion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The offer to remove previous versions after an install: what it lists, ticks, deletes and says. */
@OptIn(ExperimentalCoroutinesApi::class)
class VersionsCleanupTest {
    private val legacy = requireNotNull(AynRamScriptProfile.legacyFolder)

    @Test
    fun `lists the other versions newest first, all ticked, without the new, active and manual ones`() = withCleanup { cleanup, source, local ->
        cleanup.open(NEW, startedNew = false)
        val offer = requireNotNull(local.value.cleanup)
        assertEquals(NEW, offer.installed)
        assertEquals(listOf("8.5-16gb", "8.4-auto", "8.3-16gb"), offer.items.map { it.folder })
        assertEquals(listOf(5_000L, 4_000L, 3_000L), offer.items.map { it.bytes })
        assertEquals(offer.items.map { it.folder }.toSet(), offer.ticked)
        assertEquals(3, offer.tickedCount)
        assertTrue(source.deleted.isEmpty())
    }

    @Test
    fun `nothing opens when no other version is left`() = withCleanup(folders = listOf(NEW, ACTIVE, legacy)) { cleanup, _, local ->
        cleanup.open(NEW, startedNew = false)
        assertNull(local.value.cleanup)
    }

    @Test
    fun `after Start it waits for the new version to be active, then offers the one it replaced`() = withCleanup { cleanup, source, local ->
        cleanup.open(NEW, startedNew = true)
        assertNull(local.value.cleanup)
        source.scripts.update { it.copy(active = it.active.copy(activeFolder = NEW)) }
        assertEquals(listOf(ACTIVE, "8.5-16gb", "8.4-auto", "8.3-16gb"), local.value.cleanup?.items?.map { it.folder })
    }

    @Test
    fun `after Start that never takes over, it offers the rest once the wait is over`() = withCleanup { cleanup, _, local ->
        cleanup.open(NEW, startedNew = true)
        advanceTimeBy(VersionsCleanup.START_WAIT_MS + 1)
        assertEquals(listOf("8.5-16gb", "8.4-auto", "8.3-16gb"), local.value.cleanup?.items?.map { it.folder })
    }

    @Test
    fun `toggling unticks and ticks again, and Delete removes only the ticked ones`() = withCleanup { cleanup, source, local ->
        cleanup.open(NEW, startedNew = false)
        cleanup.toggle("8.4-auto")
        assertEquals(2, local.value.cleanup?.tickedCount)
        cleanup.toggle("8.3-16gb")
        cleanup.toggle("8.3-16gb")
        assertEquals(setOf("8.5-16gb", "8.3-16gb"), local.value.cleanup?.ticked)
        cleanup.confirm()
        assertNull(local.value.cleanup)
        assertEquals(listOf("8.5-16gb", "8.3-16gb"), source.deleted)
        assertEquals(listOf("8.5-16gb", "8.3-16gb"), source.forgotten)
        assertEquals(1, source.refreshes)
        assertEquals(UiText.Plural(R.plurals.cleanup_removed, 2, listOf(2)), local.value.message)
    }

    @Test
    fun `Delete with nothing ticked does nothing`() = withCleanup { cleanup, source, local ->
        cleanup.open(NEW, startedNew = false)
        listOf("8.5-16gb", "8.4-auto", "8.3-16gb").forEach(cleanup::toggle)
        assertEquals(0, local.value.cleanup?.tickedCount)
        cleanup.confirm()
        assertTrue(source.deleted.isEmpty())
        assertEquals(0, local.value.cleanup?.tickedCount)
    }

    @Test
    fun `a failed or newly active folder is kept and named in one message`() = withCleanup { cleanup, source, local ->
        cleanup.open(NEW, startedNew = false)
        source.failing += "8.4-auto"
        // Started from elsewhere while the offer was open.
        source.scripts.update { it.copy(active = it.active.copy(activeFolder = "8.3-16gb")) }
        cleanup.confirm()
        assertEquals(listOf("8.5-16gb"), source.deleted)
        assertEquals(listOf("8.5-16gb"), source.forgotten)
        assertEquals(1, source.refreshes)
        assertEquals(UiText.Plural(R.plurals.cleanup_partly_removed, 3, listOf(1, 3, "8.4-auto, 8.3-16gb")), local.value.message)
    }

    @Test
    fun `Keep closes the offer without deleting`() = withCleanup { cleanup, source, local ->
        cleanup.open(NEW, startedNew = false)
        cleanup.dismiss()
        assertNull(local.value.cleanup)
        assertTrue(source.deleted.isEmpty())
        assertNull(local.value.message)
    }

    private fun withCleanup(
        folders: List<String> = listOf(NEW, ACTIVE, "8.5-16gb", "8.4-auto", "8.3-16gb", legacy),
        block: suspend TestScope.(VersionsCleanup, FakeSource, MutableStateFlow<VersionsLocal>) -> Unit,
    ) = runTest(UnconfinedTestDispatcher()) {
        val source = FakeSource(folders, legacy)
        val local = MutableStateFlow(VersionsLocal())
        block(VersionsCleanup(source, local, backgroundScope), source, local)
    }

    /** Versions in scan order (newest first), [ACTIVE] active; each folder's size is its minor version × 1000. */
    private class FakeSource(folders: List<String>, override val legacyFolder: String?) : CleanupSource {
        override val scripts = MutableStateFlow(
            ScriptSnapshot(
                loaded = true,
                versions = folders.map { version(it) },
                active = ScriptSnapshot.EMPTY_ACTIVE.copy(activeFolder = ACTIVE),
            ),
        )
        val deleted = mutableListOf<String>()
        val forgotten = mutableListOf<String>()
        val failing = mutableSetOf<String>()
        var refreshes = 0

        override suspend fun sizeOf(folder: String): Long = folder.substringAfter('.').substringBefore('-').toLong() * 1_000

        override suspend fun delete(folder: String): Result<Unit> =
            if (folder in failing) Result.failure(IllegalStateException("could not delete $folder")) else Result.success(Unit).also { deleted += folder }

        override suspend fun forget(folder: String) {
            forgotten += folder
        }

        override suspend fun refresh() {
            refreshes++
        }

        private fun version(folder: String): InstalledVersion {
            val (tag, pkg) = InstalledVersion.splitFolderName(folder)
            return InstalledVersion(folder, tag, pkg, "/sdcard/Download/AynRamScript/$folder", null, emptyList(), false, 0)
        }
    }

    private companion object {
        const val NEW = "8.7-16gb"
        const val ACTIVE = "8.6-16gb"
    }
}
