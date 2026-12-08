package jr.brian.thorsm.data

import jr.brian.thorsm.data.history.RunHistoryCodec
import jr.brian.thorsm.data.script.ScriptCommand
import jr.brian.thorsm.domain.RunRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class RunHistoryCodecTest {
    @Test
    fun `round trip`() {
        val records = listOf(
            RunRecord("8.3-16gb", ScriptCommand.START_PLUS, 1_000L, viaRoot = true),
            RunRecord("8.2-auto", ScriptCommand.STOP, 2_000L, viaRoot = false),
        )
        assertEquals(records, RunHistoryCodec.decode(RunHistoryCodec.encode(records)))
    }

    @Test
    fun `broken lines are skipped`() {
        assertEquals(1, RunHistoryCodec.decode("x\tNOPE\t1\t1\n8.3-16gb\tSTOP\t5\t0\nbad").size)
    }
}
