package jr.brian.thorsm.ui.versions

import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which installed version cards show Locked, from the folder the script has locked. */
class VersionsLockedTest {
    private val legacy = requireNotNull(AynRamScriptProfile.legacyFolder)

    private fun state(lockedFolder: String?) = VersionsUiState(snapshot = ScriptSnapshot(profile = AynRamScriptProfile), lockedFolder = lockedFolder)

    @Test
    fun `nothing is locked without a locked folder`() {
        val state = state(null)
        assertFalse(state.isLocked("9.4-auto"))
        assertFalse(state.isLocked(legacy))
    }

    @Test
    fun `only the locked version folder is locked`() {
        val state = state("9.4-auto")
        assertTrue(state.isLocked("9.4-auto"))
        assertFalse(state.isLocked("9.3-auto"))
        assertFalse(state.isLocked(legacy))
    }

    @Test
    fun `a locked install root locks every version in it`() {
        val state = state(legacy)
        assertTrue(state.isLocked(legacy))
        assertTrue(state.isLocked("9.4-auto"))
        assertTrue(state.isLocked("9.3-16gb"))
    }
}
