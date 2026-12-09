package jr.brian.thorsm.ui.versions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Release notes as shown in Browse: GitHub's HTML extras dropped, the words kept. */
class ReleaseNotesTextTest {
    @Test
    fun `the Obtainium badge block at the end of AynRamScript's notes is dropped`() {
        val notes = """
            Bug fix and diagnostics update.

            To get a notice when a new version is out, you can track it with Obtainium.

            <p align="center">
              <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%221475578462%22%7D"><img alt="Track it with Obtainium" height="80" src="https://github.com/user-attachments/assets/713d71c5"/></a>
            </p>
        """.trimIndent()
        val readable = ReleaseNotesText.readable(notes)
        assertEquals(
            "Bug fix and diagnostics update.\n\nTo get a notice when a new version is out, you can track it with Obtainium.",
            readable,
        )
        assertFalse(readable.contains("obtainium://"))
    }

    @Test
    fun `plain notes stay as they are`() {
        val notes = "Both start files open the menu, and `dropcache_run_plus.sh` is the one you need.\n\n- Fixed a crash\n- Faster drops"
        assertEquals(notes, ReleaseNotesText.readable(notes))
    }

    @Test
    fun `angle brackets that are not HTML stay`() {
        val notes = "Unpack it into <your folder> and run it. RAM < 12 GB uses the 8 GB package."
        assertEquals(notes, ReleaseNotesText.readable(notes))
    }

    @Test
    fun `line breaks become new lines and comments go`() {
        val notes = "First line<br>Second line<BR/>Third<!-- hidden\nnote -->"
        assertEquals("First line\nSecond line\nThird", ReleaseNotesText.readable(notes))
    }

    @Test
    fun `blank runs left by removed blocks shrink to one blank line`() {
        val notes = "Intro\n\n<div>\n</div>\n\n\n\nOutro   "
        assertEquals("Intro\n\nOutro", ReleaseNotesText.readable(notes))
    }

    @Test
    fun `text inside formatting tags is kept`() {
        assertEquals("Use the 16 GB package.", ReleaseNotesText.readable("Use the <b>16 GB</b> package."))
    }
}
