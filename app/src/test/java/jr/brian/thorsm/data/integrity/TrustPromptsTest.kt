package jr.brian.thorsm.data.integrity

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TrustPromptsTest {
    private val savescript = TrustRequest("savescript", "SaveScript", "v0.1.3", "/sdcard/Download/SaveScript/v0.1.3")
    private val aynramscript = TrustRequest("aynramscript", "AynRamScript", "8.4-16gb", "/sdcard/Download/AYNRAMSCRIPT/8.4-16gb")

    @Test
    fun `the question shows until it is answered`() = runTest {
        val prompts = TrustPrompts()
        val answer = async { prompts.ask(savescript) }
        runCurrent()
        assertEquals(savescript, prompts.request.first())
        prompts.answer(savescript, TrustAnswer.TRUST)
        assertEquals(TrustAnswer.TRUST, answer.await())
        assertNull(prompts.request.first())
    }

    @Test
    fun `an answer to a question no longer shown is ignored`() = runTest {
        val prompts = TrustPrompts()
        val answer = async { prompts.ask(savescript) }
        runCurrent()
        prompts.answer(aynramscript, TrustAnswer.TRUST)
        runCurrent()
        assertFalse(answer.isCompleted)
        prompts.answer(savescript, TrustAnswer.CANCEL)
        assertEquals(TrustAnswer.CANCEL, answer.await())
    }

    @Test
    fun `questions take turns`() = runTest {
        val prompts = TrustPrompts()
        val first = async { prompts.ask(savescript) }
        val second = async { prompts.ask(aynramscript) }
        runCurrent()
        assertEquals(savescript, prompts.request.first())
        prompts.answer(savescript, TrustAnswer.REINSTALL)
        runCurrent()
        assertEquals(aynramscript, prompts.request.first())
        prompts.answer(aynramscript, TrustAnswer.TRUST)
        assertEquals(TrustAnswer.REINSTALL, first.await())
        assertEquals(TrustAnswer.TRUST, second.await())
    }

    @Test
    fun `a caller that goes away takes its question with it`() = runTest {
        val prompts = TrustPrompts()
        val job = launch { prompts.ask(savescript) }
        runCurrent()
        assertEquals(savescript, prompts.request.first())
        job.cancel()
        runCurrent()
        assertNull(prompts.request.first())
    }
}
