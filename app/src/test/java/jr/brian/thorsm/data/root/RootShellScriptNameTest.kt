package jr.brian.thorsm.data.root

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.TestProfiles
import jr.brian.thorsm.data.script.RuntimeProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RootShellScriptNameTest {
    @Test
    fun `the same command always gets the same safe name`() {
        val name = RootShell.scriptName(RuntimeProbe.COMMAND)
        assertEquals(name, RootShell.scriptName(RuntimeProbe.COMMAND))
        assertTrue(name, ShellSafe.isSafeName(name))
        assertTrue(name, name.matches(Regex("[0-9a-f]{64}\\.sh")))
    }

    @Test
    fun `commands with the same hashCode get different names`() {
        // "Aa" and "BB" share String.hashCode, which the old names used.
        assertEquals("echo Aa".hashCode(), "echo BB".hashCode())
        assertNotEquals(RootShell.scriptName("echo Aa"), RootShell.scriptName("echo BB"))
    }

    @Test
    fun `two profiles' probes never share a script file`() {
        val ayn = RuntimeProbe.command(AynRamScriptProfile.runtime)
        val other = RuntimeProbe.command(TestProfiles.OTHER.runtime)
        assertNotEquals(ayn, other)
        assertNotEquals(RootShell.scriptName(ayn), RootShell.scriptName(other))
    }
}
