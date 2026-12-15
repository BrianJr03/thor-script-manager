package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ConfKey
import jr.brian.thorsm.data.profile.ConfKeyType
import jr.brian.thorsm.data.profile.ProfileValidator
import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The generic settings rows: which keys a version knows, how values read, and the one line a change rewrites. */
class ConfKeysTest {
    private val toggle = ConfKey("STATES", ConfKeyType.Toggle(on = "1", off = "0"), default = "0")
    private val choice = ConfKey("PLUS_ZONE", ConfKeyType.Choice(listOf("normal", "movable")), default = "normal")
    private val number = ConfKey("KEEP", ConfKeyType.Number(listOf(3, 5, 10), min = 1, max = 999), default = "10")
    private val keys = listOf(toggle, choice, number)

    @Test
    fun `a toggle takes its two values only`() {
        assertTrue(ConfKeys.isValid(toggle.type, "1"))
        assertTrue(ConfKeys.isValid(toggle.type, "0"))
        listOf("", "on", "2", " 1").forEach { assertFalse(it, ConfKeys.isValid(toggle.type, it)) }
        assertEquals(listOf("1", "0"), ConfKeys.choices(toggle.type, "yes"))
    }

    @Test
    fun `a choice takes its listed words only`() {
        assertTrue(ConfKeys.isValid(choice.type, "movable"))
        listOf("", "Normal", "zone").forEach { assertFalse(it, ConfKeys.isValid(choice.type, it)) }
        assertEquals(listOf("normal", "movable"), ConfKeys.choices(choice.type, "movable"))
    }

    @Test
    fun `a number takes plain digits in its range`() {
        listOf("1", "10", "999").forEach { assertTrue(it, ConfKeys.isValid(number.type, it)) }
        listOf("0", "1000", "-5", "+5", "ten", "", "1 0", "99999999999").forEach { assertFalse(it, ConfKeys.isValid(number.type, it)) }
    }

    @Test
    fun `a number set by hand shows as its own chip in order, a bad one doesn't`() {
        assertEquals(listOf("3", "5", "7", "10"), ConfKeys.choices(number.type, "7"))
        assertEquals(listOf("3", "5", "10"), ConfKeys.choices(number.type, "seven"))
        assertEquals(listOf("3", "5", "10"), ConfKeys.choices(number.type, "10"))
    }

    @Test
    fun `values come from the active lines, the default when none, as-is when malformed`() {
        val conf = "# comment\nSTATES=1\nKEEP=ten # by hand\n#PLUS_ZONE=movable\n"
        val rows = ConfKeys.read(conf, null, keys).associateBy { it.key.key }

        assertEquals(ConfKeyValue(toggle, "1", inFile = true), rows["STATES"])
        assertEquals(ConfKeyValue(choice, "normal", inFile = false), rows["PLUS_ZONE"])
        val keep = requireNotNull(rows["KEEP"])
        assertEquals("ten", keep.value)
        assertFalse(keep.valid)
    }

    @Test
    fun `the last active line wins, like the scripts read it`() {
        val rows = ConfKeys.read("KEEP=5\nKEEP=20\n", null, listOf(number))
        assertEquals("20", rows.single().value)
    }

    @Test
    fun `a key neither the file nor the example mentions belongs to a newer version and is left out`() {
        assertEquals(listOf("STATES"), ConfKeys.read("STATES=0\n", null, keys).map { it.key.key })
        assertEquals(listOf("STATES", "KEEP"), ConfKeys.read("STATES=0\n", "#KEEP=10\n", keys).map { it.key.key })
        assertEquals(emptyList<ConfKeyValue>(), ConfKeys.read(null, "STATES=0\n", keys))
        // A key that only appears inside another line's text doesn't count.
        assertEquals(emptyList<ConfKeyValue>(), ConfKeys.read("# set STATES=1 to back up states\n", null, listOf(toggle)))
    }

    @Test
    fun `a write changes that one line and keeps every comment and unknown line`() {
        val conf = "# SaveScript settings\n\n# 1 = states\nSTATES=0\n\nEMU_x=\"a|b|-\"\nUNKNOWN=1\n"
        val written = ConfKeys.withValue(conf, toggle, "1")

        assertEquals(conf.replace("STATES=0", "STATES=1"), written)
        assertEquals("1", ConfKeys.read(written, null, listOf(toggle)).single().value)
    }

    @Test
    fun `a write over a malformed value replaces it and keeps its trailing comment`() {
        val written = ConfKeys.withValue("KEEP=ten # mine\n", number, "20")
        assertEquals("KEEP=20 # mine\n", written)
    }

    @Test
    fun `a commented example line becomes the active one`() {
        val example = "# Where Plus puts the RAM.\n#PLUS_ZONE=movable\n\n#PLUS_RESTORE=0\n"
        val written = ConfKeys.withValue(example, choice, "movable")
        assertEquals("# Where Plus puts the RAM.\nPLUS_ZONE=movable\n\n#PLUS_RESTORE=0\n", written)
    }

    @Test
    fun `a missing key is added at the end, CRLF files keep CRLF`() {
        assertEquals("A=1\nKEEP=5\n", ConfKeys.withValue("A=1\n", number, "5"))
        assertEquals("A=1\r\nKEEP=5\r\n", ConfKeys.withValue("A=1\r\n", number, "5"))
    }

    @Test
    fun `a value the script wouldn't take is never written`() {
        assertThrows(IllegalArgumentException::class.java) { ConfKeys.withValue("", number, "0") }
        assertThrows(IllegalArgumentException::class.java) { ConfKeys.withValue("", choice, "fast; reboot") }
        assertThrows(IllegalArgumentException::class.java) { ConfKeys.withValue("", toggle, "") }
    }

    @Test
    fun `the built-in keys have valid defaults and SaveScript's match its example`() {
        assertEquals(emptyList<String>(), ProfileValidator.problems(listOf(SaveScriptProfile, AynRamScriptProfile)))
        val saveScript = requireNotNull(SaveScriptProfile.config).keys
        // savescript.conf.example's active lines for these keys (SaveScript 0.1.8).
        val example = "STATES=0\nKEEP=10\nKEEP_DAILY=7\nINTERVAL=30\nAZAHAR_FULL_SDMC=0\n"
        ConfKeys.read(example, null, saveScript).forEach { assertEquals(it.key.key, it.key.default, it.value) }
        assertEquals(saveScript.size, ConfKeys.read(example, null, saveScript).size)
    }

    @Test
    fun `the validator reports a bad default and a duplicate key`() {
        val config = requireNotNull(SaveScriptProfile.config)
        val bad = SaveScriptProfile.copy(config = config.copy(keys = listOf(number.copy(default = "0"), number)))
        val problems = ProfileValidator.problems(bad)
        assertTrue(problems.toString(), problems.any { "default '0'" in it })
        assertTrue(problems.toString(), problems.any { "duplicate config key KEEP" in it })
    }
}
