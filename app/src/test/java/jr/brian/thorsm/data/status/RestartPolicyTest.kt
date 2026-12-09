package jr.brian.thorsm.data.status

import jr.brian.thorsm.domain.RunState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The status check's automatic restart: only with the switch on, only after a kill, at most once every 5 minutes. */
class RestartPolicyTest {
    private val save = "savescript"
    private val ayn = "aynramscript"
    private var clock = 0L
    private val policy = RestartPolicy(now = { clock })

    @Test
    fun `switch off - never restarts`() {
        repeat(3) {
            assertFalse(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = false))
            clock += RestartPolicy.MIN_GAP_MS
        }
    }

    @Test
    fun `only a script that stopped unexpectedly restarts`() {
        assertFalse(policy.shouldRestart(save, RunState.STOPPED, enabled = true))
        assertFalse(policy.shouldRestart(save, RunState.RUNNING, enabled = true))
        assertFalse(policy.shouldRestart(save, null, enabled = true))
        assertTrue(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = true))
    }

    @Test
    fun `at most once every 5 minutes per script`() {
        assertTrue(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = true))
        // The next 45 s checks find it dead again (the restart failed): no new start until 5 minutes have passed.
        clock += 45_000
        assertFalse(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = true))
        clock = RestartPolicy.MIN_GAP_MS - 1
        assertFalse(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = true))
        // Another script has its own gap.
        assertTrue(policy.shouldRestart(ayn, RunState.STOPPED_UNEXPECTEDLY, enabled = true))
        clock = RestartPolicy.MIN_GAP_MS
        assertTrue(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = true))
        assertFalse(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = true))
    }

    @Test
    fun `a check that doesn't restart doesn't use up the gap`() {
        assertFalse(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = false))
        assertTrue(policy.shouldRestart(save, RunState.STOPPED_UNEXPECTEDLY, enabled = true))
    }
}
