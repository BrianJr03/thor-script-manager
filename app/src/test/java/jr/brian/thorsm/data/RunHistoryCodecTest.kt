package jr.brian.thorsm.data

import jr.brian.thorsm.data.history.RunHistoryCodec
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.domain.RunRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class RunHistoryCodecTest {
    @Test
    fun `round trip`() {
        val records = listOf(
            RunRecord("8.3-16gb", AynRamScriptCommands.START_PLUS, 1_000L, viaRoot = true),
            RunRecord("8.2-auto", AynRamScriptCommands.STOP, 2_000L, viaRoot = false),
        )
        assertEquals(records, RunHistoryCodec.decode(RunHistoryCodec.encode(records)))
    }

    @Test
    fun `broken lines are skipped`() {
        assertEquals(1, RunHistoryCodec.decode("x\tNOPE\t1\t1\n8.3-16gb\tSTOP\t5\t0\nbad").size)
    }

    @Test
    fun `records written by the enum versions still decode`() {
        // Written by builds before commands came from the profile: the command column is the old enum name.
        val stored = listOf(
            "8.3-16gb\tSTART_PLUS\t1\t1", "8.4-auto\tSTART\t2\t0", "8.4-auto\tSTOP\t3\t1", "8.4-auto\tREPORT\t4\t1",
            "8.4-auto\tAPPS\t5\t1", "8.4-auto\tAUTOSTART_ON\t6\t1", "8.4-auto\tAUTOSTART_OFF\t7\t0", "8.4-auto\tUNINSTALL\t8\t1",
        ).joinToString("\n")
        val decoded = RunHistoryCodec.decode(stored)
        assertEquals(AynRamScriptProfile.commands, decoded.map { it.command })
        assertEquals(RunRecord("8.3-16gb", AynRamScriptCommands.START_PLUS, 1L, viaRoot = true), decoded.first())
        assertEquals(stored, RunHistoryCodec.encode(decoded))
    }
}
