package jr.brian.thorsm.ui.panel

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.profile.capabilities
import org.junit.Assert.assertEquals
import org.junit.Test

/** The bottom screen's live card follows the shown script's capabilities, never its id. */
class PanelLiveCardTest {
    @Test
    fun `AynRamScript keeps its memory card`() {
        assertEquals(PanelLiveCard.MEMORY, AynRamScriptProfile.capabilities.panelLiveCard())
    }

    @Test
    fun `SaveScript shows its own CPU and memory`() {
        assertEquals(PanelLiveCard.SCRIPT_USE, SaveScriptProfile.capabilities.panelLiveCard())
        // Any script with a process to read and no memory card gets it.
        assertEquals(PanelLiveCard.SCRIPT_USE, TestProfiles.OTHER.capabilities.panelLiveCard())
    }

    @Test
    fun `a script with neither shows no card`() {
        val noProcess = SaveScriptProfile.copy(runtime = SaveScriptProfile.runtime.copy(pidFile = null))
        assertEquals(PanelLiveCard.NONE, noProcess.capabilities.panelLiveCard())
    }
}
