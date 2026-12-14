package jr.brian.thorsm.ui.settings

import jr.brian.thorsm.data.apps.AppKeep
import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The App backups to keep card: its chips, what a choice writes, and the line it rewrites. */
class AppKeepOptionTest {
    private val spec = requireNotNull(SaveScriptProfile.appBackups)

    @Test
    fun `the offered counts run from 1 to 10 and hold the default`() {
        assertEquals(listOf(1, 2, 3, 5, 10), spec.keepChoices)
        assertTrue(spec.defaultKeep in spec.keepChoices)
    }

    @Test
    fun `the selected count writes nothing, another one does`() {
        val option = AppKeepOption.of("v0.1.8", spec.keepChoices, 3)
        assertFalse(option.changes(3))
        assertTrue(option.changes(5))
    }

    @Test
    fun `a count set by hand shows as its own chip, in order`() {
        assertEquals(listOf(1, 2, 3, 5, 7, 10), AppKeepOption.of("v0.1.8", spec.keepChoices, 7).choices)
        assertEquals(spec.keepChoices, AppKeepOption.of("v0.1.8", spec.keepChoices, 3).choices)
    }

    @Test
    fun `a new count rewrites only its own line, and reads back`() {
        val conf = "DEST=/sdcard/SaveBackups\n# whole app backups\nAPP_KEEP=3\nINTERVAL=30\n"
        val written = AppKeep.with(conf, spec, 5)
        assertEquals("DEST=/sdcard/SaveBackups\n# whole app backups\nAPP_KEEP=5\nINTERVAL=30\n", written)
        assertEquals(5, AppKeep.of(written, spec))
        // A file without the line gets one.
        assertEquals(10, AppKeep.of(AppKeep.with("DEST=/sdcard/SaveBackups\n", spec, 10), spec))
        assertThrows(IllegalArgumentException::class.java) { AppKeep.with(conf, spec, 0) }
    }
}
