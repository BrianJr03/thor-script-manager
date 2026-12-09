package jr.brian.thorsm.data.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptCommandTest {
    private val folder = "/sdcard/Download/AynRamScript/8.6-auto"

    @Test
    fun `only starts open the window, and only when the folder ships it`() {
        assertTrue(ScriptCommand.START_PLUS.opensWindow(folderHasPicker = true))
        assertTrue(ScriptCommand.START.opensWindow(folderHasPicker = true))
        assertFalse(ScriptCommand.START_PLUS.opensWindow(folderHasPicker = false))
        ScriptCommand.entries.filterNot { it.isStart }.forEach { command ->
            assertFalse(command.name, command.opensWindow(folderHasPicker = true))
        }
    }

    @Test
    fun `detached line runs the same command in the background with no output`() {
        assertEquals(
            "sh '$folder/dropcache_ctl.sh' start plus > /dev/null 2>&1 &",
            ScriptCommand.START_PLUS.detachedShellLine(folder),
        )
        assertEquals(
            ScriptCommand.START.shellLine(folder) + " > /dev/null 2>&1 &",
            ScriptCommand.START.detachedShellLine(folder),
        )
    }
}
