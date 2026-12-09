package jr.brian.thorsm.data.script

import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeProbeTest {
    @Test
    fun `parses a running copy`() {
        val probe = RuntimeProbe.parse(
            "version=8.3\ntuning=16gb\npid=28149\nrunning=1\nmode=plus\nautostart=0\nbody_md5=abc\ntuning_md5=def\n",
        )
        assertEquals("8.3", probe.version)
        assertEquals("16gb", probe.tuning)
        assertEquals(28149, probe.pid)
        assertTrue(probe.running)
        assertEquals("plus", probe.mode)
        assertFalse(probe.autostart)
        assertEquals(listOf("abc", "def"), probe.fingerprints)
    }

    @Test
    fun `parses the single line the root shell returns`() {
        val probe = RuntimeProbe.parse("version=8.4|tuning=16gb|pid=13412|running=1|mode=plus|autostart=0|body_md5=ab|tuning_md5=cd")
        assertEquals("8.4", probe.version)
        assertEquals(13412, probe.pid)
        assertTrue(probe.running)
        assertFalse(probe.autostart)
        assertEquals("cd", probe.fingerprints[1])
    }

    @Test
    fun `stale pid is not running`() {
        assertFalse(RuntimeProbe.parse("version=8.4|pid=99|running=0|autostart=").running)
    }

    @Test
    fun `nothing installed`() {
        val probe = RuntimeProbe.parse("version=\ntuning=\npid=\nrunning=0\nmode=\nautostart=0\nbody_md5=\ntuning_md5=")
        assertNull(probe.version)
        assertNull(probe.pid)
        assertFalse(probe.running)
        assertEquals(listOf(null, null), probe.fingerprints)
    }

    @Test
    fun `command reads the documented paths`() {
        listOf(ScriptFiles.RUN_BODY, ScriptFiles.RUN_LOCK_PID, ScriptFiles.RUN_MODE, ScriptFiles.BOOT_FILE).forEach {
            assertTrue(it, RuntimeProbe.COMMAND.contains(it))
        }
    }

    @Test
    fun `package for MemTotal matches the auto tuning`() {
        assertEquals(ScriptPackage.GB16, ScriptPackage.forMemTotal(15_621_188))
        assertEquals(ScriptPackage.GB12, ScriptPackage.forMemTotal(11_500_000))
        assertEquals(ScriptPackage.GB8, ScriptPackage.forMemTotal(7_600_000))
        assertEquals(ScriptPackage.AUTO, ScriptPackage.forMemTotal(0))
    }

    @Test
    fun `command line quotes the folder`() {
        assertEquals(
            "sh '/sdcard/Download/AynRamScript/8.3-16gb/dropcache_ctl.sh' start plus",
            CommandLines.shellLine(AynRamScriptProfile, AynRamScriptCommands.START_PLUS, "/sdcard/Download/AynRamScript/8.3-16gb"),
        )
    }
}
