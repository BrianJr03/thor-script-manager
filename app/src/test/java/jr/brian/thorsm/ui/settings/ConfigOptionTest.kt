package jr.brian.thorsm.ui.settings

import jr.brian.thorsm.data.conf.ConfKeyValue
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ConfKey
import jr.brian.thorsm.data.profile.ConfKeyType
import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The More settings card's state: which rows it shows and which choices write the file. */
class ConfigOptionTest {
    private val keys = requireNotNull(SaveScriptProfile.config).keys
    private val keep = keys.first { it.key == "KEEP" }
    private val states = keys.first { it.key == "STATES" }

    @Test
    fun `every built-in key has its words`() {
        (keys + requireNotNull(AynRamScriptProfile.config).keys).forEach { assertNotNull(it.key, ConfKeyTexts.of(it.key)) }
    }

    @Test
    fun `rows without words are dropped and no rows means no card`() {
        val unknown = ConfKey("NOT_LABELED", ConfKeyType.Toggle("1", "0"), "0")
        val option = ConfigOption.of("v0.1.8", listOf(ConfKeyValue(keep, "10", true), ConfKeyValue(unknown, "0", true)))
        assertEquals(listOf("KEEP"), option?.rows?.map { it.key.key })
        assertNull(ConfigOption.of("v0.1.8", listOf(ConfKeyValue(unknown, "0", true))))
        assertNull(ConfigOption.of("v0.1.8", emptyList()))
    }

    @Test
    fun `the value already read writes nothing, another valid one does`() {
        val option = requireNotNull(ConfigOption.of("v0.1.8", listOf(ConfKeyValue(keep, "10", inFile = false))))
        assertFalse(option.changes("KEEP", "10"))
        assertTrue(option.changes("KEEP", "20"))
        assertFalse(option.changes("KEEP", "0"))
        assertFalse(option.changes("STATES", "1"))
    }

    @Test
    fun `a malformed value is replaced by any valid choice`() {
        val option = requireNotNull(ConfigOption.of("v0.1.8", listOf(ConfKeyValue(states, "yes", inFile = true))))
        assertTrue(option.changes("STATES", "0"))
        assertTrue(option.changes("STATES", "1"))
    }
}
