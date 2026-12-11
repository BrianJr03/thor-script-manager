package jr.brian.thorsm.data.games

import jr.brian.thorsm.data.profile.SaveScriptCommands
import jr.brian.thorsm.data.profile.SaveScriptProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesScanTest {
    private val spec = requireNotNull(SaveScriptProfile.games)
    private val all = SaveScriptCommands.GAMES

    @Test
    fun `0_1_7 and newer make one emulator's games, older versions keep games all`() {
        assertTrue(GamesScan.perEmulator(spec, "0.1.7"))
        assertTrue(GamesScan.perEmulator(spec, "0.1.10"))
        assertTrue(GamesScan.perEmulator(spec, "0.2.0-dev"))
        assertFalse(GamesScan.perEmulator(spec, "0.1.6"))
        assertFalse(GamesScan.perEmulator(spec, null))
        assertFalse(GamesScan.perEmulator(spec.copy(perEmulator = null), "9.9.9"))
    }

    @Test
    fun `a picker's command names its emulator, quoted, and keeps the GAMES id and output file`() {
        val one = GamesScan.command(all, spec, "0.1.7", "droiddeck")
        assertEquals("games 'droiddeck'", one.args)
        assertEquals(all.id, one.id)
        assertEquals(all.outputFile, one.outputFile)
        assertEquals(all.kind, one.kind)
    }

    @Test
    fun `games all stays for an older version, no emulator, or an id that isn't a safe word`() {
        assertSame(all, GamesScan.command(all, spec, "0.1.6", "droiddeck"))
        assertSame(all, GamesScan.command(all, spec, null, "droiddeck"))
        assertSame(all, GamesScan.command(all, spec, "0.1.7", null))
        assertSame(all, GamesScan.command(all, spec, "0.1.7", "x; rm -rf /"))
        assertSame(all, GamesScan.command(all, spec, "0.1.7", "-all"))
    }

    @Test
    fun `the start skips a list under 10 minutes old, and makes an older one again`() {
        val list = list(time = NOW - 60)
        assertEquals(StartUpScan.Skip, GamesScan.startUp(list, listOf("ppsspp"), perEmulator = false, nowSeconds = NOW))
        val old = list(time = NOW - GamesScan.FRESH_SECONDS)
        assertEquals(StartUpScan.All, GamesScan.startUp(old, listOf("ppsspp"), perEmulator = false, nowSeconds = NOW))
        assertEquals(StartUpScan.All, GamesScan.startUp(null, listOf("ppsspp"), perEmulator = false, nowSeconds = NOW))
        // A time in the future (the clock moved back) isn't trusted.
        assertEquals(StartUpScan.All, GamesScan.startUp(list(time = NOW + 60), null, perEmulator = false, nowSeconds = NOW))
    }

    @Test
    fun `per emulator, the start makes only the enabled emulators whose lines are stale`() {
        val list = list(
            time = NOW - 30,
            scans = mapOf("droiddeck" to EmulatorScan.SCANNED, "ppsspp" to EmulatorScan.SCANNED, "dolphin" to EmulatorScan.SCANNED),
            scanTimes = mapOf("droiddeck" to NOW - 30, "ppsspp" to NOW - 3_600),
        )
        // dolphin's 3-field line counts at the list's time; melonds isn't in the list yet.
        assertEquals(
            StartUpScan.PerEmulator(listOf("ppsspp", "melonds")),
            GamesScan.startUp(list, listOf("droiddeck", "ppsspp", "dolphin", "melonds"), perEmulator = true, nowSeconds = NOW),
        )
        assertEquals(StartUpScan.Skip, GamesScan.startUp(list, listOf("droiddeck", "dolphin"), perEmulator = true, nowSeconds = NOW))
        assertEquals(
            StartUpScan.PerEmulator(listOf("ppsspp")),
            GamesScan.startUp(null, listOf("ppsspp"), perEmulator = true, nowSeconds = NOW),
        )
        // Without a watch list it can't tell which ones: the whole list, as before.
        assertEquals(StartUpScan.All, GamesScan.startUp(list(time = NOW - 3_600), null, perEmulator = true, nowSeconds = NOW))
    }

    private fun list(
        time: Long,
        scans: Map<String, EmulatorScan> = emptyMap(),
        scanTimes: Map<String, Long> = emptyMap(),
    ) = GamesList(time, "0.1.7", emptyList(), scans = scans, scanTimes = scanTimes)

    private companion object {
        const val NOW = 1_765_200_000L
    }
}
