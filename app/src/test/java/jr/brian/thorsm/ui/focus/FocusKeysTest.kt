package jr.brian.thorsm.ui.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Finding a control again by its place in the composition, after its section was composed again. */
class FocusKeysTest {
    private class Control(val name: String)

    private val keys = FocusKeys<Control>()
    private val reported = mutableListOf<FocusKey>()

    init {
        keys.onFocused = { reported += it }
    }

    @Test
    fun `a control composed again at the same place resolves to the new one`() {
        val before = Control("restart")
        keys.register(HASH, before)
        keys.focused(HASH, before)
        val key = reported.single()
        // The section leaves and comes back: a new control (and focus handle) at the same place.
        keys.unregister(HASH, before)
        assertNull(keys.resolve(key))
        val after = Control("restart")
        keys.register(HASH, after)
        assertSame(after, keys.resolve(key))
    }

    @Test
    fun `controls that share a hash are told apart by their order`() {
        val first = Control("a")
        val second = Control("b")
        keys.register(HASH, first)
        keys.register(HASH, second)
        keys.focused(HASH, second)
        assertEquals(FocusKey(HASH, 1), reported.single())
        assertSame(second, keys.resolve(FocusKey(HASH, 1)))
        assertSame(first, keys.resolve(FocusKey(HASH, 0)))
    }

    @Test
    fun `a control that isn't registered reports nothing`() {
        keys.focused(HASH, Control("stray"))
        assertEquals(emptyList<FocusKey>(), reported)
    }

    @Test
    fun `a key whose control is gone resolves to nothing`() {
        val only = Control("only")
        keys.register(HASH, only)
        assertNull(keys.resolve(FocusKey(HASH, 1)))
        assertNull(keys.resolve(FocusKey(OTHER_HASH, 0)))
        keys.unregister(HASH, only)
        assertNull(keys.resolve(FocusKey(HASH, 0)))
    }

    private companion object {
        const val HASH = 42
        const val OTHER_HASH = 7
    }
}
