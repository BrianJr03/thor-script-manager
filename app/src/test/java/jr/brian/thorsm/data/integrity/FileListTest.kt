package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SelfUpdateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** AynRamScript's dropcache_files.txt, read the way its own update reads it. */
class FileListTest {
    private val spec = requireNotNull(AynRamScriptProfile.selfUpdate)

    @Test
    fun `9_1's list gives its package, version and sums`() {
        val list = requireNotNull(FileList.parse(LIST_9_1, spec))
        assertEquals("auto", list.pkg)
        assertEquals("9.1", list.version)
        assertEquals(setOf("README.txt", "dropcache_body.sh", "dropcache_update.sh"), list.sums.keys)
        assertEquals(BODY_SUM, list.sums["dropcache_body.sh"])
    }

    @Test
    fun `CRLF and blank lines are fine`() {
        assertEquals("9.1", FileList.parse(LIST_9_1.replace("\n", "\r\n") + "\r\n\r\n", spec)?.version)
    }

    @Test
    fun `another header, a bad sum or an unsafe name makes it unreadable`() {
        assertNull(FileList.parse(LIST_9_1.replace("AynRamScript files", "SaveScript files"), spec))
        assertNull(FileList.parse(LIST_9_1.replace(BODY_SUM, "abc"), spec))
        assertNull(FileList.parse(LIST_9_1.replace("dropcache_body.sh", "../dropcache_body.sh"), spec))
        assertNull(FileList.parse(LIST_9_1.replace("version 9.1", "version 9.1;reboot"), spec))
        assertNull(FileList.parse("", spec))
    }

    @Test
    fun `the placeholders can come in either order`() {
        val reversed = SelfUpdateSpec("files.txt", "# files {version} for {package}")
        val list = requireNotNull(FileList.parse("# files 0.2.0 for all\n$BODY_SUM  ctl.sh\n", reversed))
        assertEquals("all", list.pkg)
        assertEquals("0.2.0", list.version)
    }

    private companion object {
        const val BODY_SUM = "aa8fd5ff759137ef5142ab3619198d0d6e6b799e9ee998a4482f08d26179622c"
        val LIST_9_1 = """
            # AynRamScript files, package auto, version 9.1
            5e81d87e48f931bd17891922d028c0039833424e2a18f5aead8ca2439fdc104c  README.txt
            $BODY_SUM  dropcache_body.sh
            dd3b2a7256389ee59466f3b4b06bb73572688b8f706e6cc0da907be90422594f  dropcache_update.sh
        """.trimIndent() + "\n"
    }
}
