package jr.brian.thorsm.golden

import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.data.games.GamesList
import jr.brian.thorsm.data.games.GamesListParser
import jr.brian.thorsm.data.games.GamesScan
import jr.brian.thorsm.data.games.GamesSnapshot
import jr.brian.thorsm.data.games.StartUpScan
import jr.brian.thorsm.ui.tools.GamesEmpty
import jr.brian.thorsm.ui.tools.GamesPicker
import jr.brian.thorsm.ui.tools.GamesPickerView
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.states
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * savescript_games.txt as SaveScript 0.1.7 writes it (save-script #83's harness: `EMU_alpha`, `EMU_beta` and
 * `EMU_gamma`, `ENABLED=alpha,beta`): `games all`, then `games <emu>` merges, an emulator that isn't enabled, one
 * turned off since, a 0.1.6 file merged, and a merge with no file before it. Parsed and pinned to checked-in snapshots,
 * with what the pickers and the app start make of each.
 */
class SaveScriptGamesMergeGoldenTest {
    @Test
    fun `every games file reads the same as last time`() {
        NAMES.forEach { name -> Golden.check("$DIR/$name.golden", describe(parse(name))) }
    }

    @Test
    fun `a merge keeps the other emulators' lines and their own scan time`() {
        val all = parse("games_all")
        val merged = parse("games_one_merged")
        assertEquals(all.unitsOf("beta"), merged.unitsOf("beta"))
        assertEquals(all.scannedAt("beta"), merged.scannedAt("beta"))
        assertTrue(merged.scannedAt("alpha")!! > merged.scannedAt("beta")!!)
        assertEquals(15L, merged.unitsOf("alpha").single().bytes)
    }

    @Test
    fun `a 0_1_6 file merged keeps its time on the kept emulator`() {
        val merged = parse("games_016_merged")
        assertEquals("0.1.7", merged.version)
        assertEquals(1_700_000_000L, merged.scannedAt("beta"))
        assertTrue(merged.skipped.isEmpty())
    }

    @Test
    fun `an emulator that isn't enabled, or was turned off, reads as not watched`() {
        listOf("games_not_enabled" to "gamma", "games_turned_off" to "beta").forEach { (name, emu) ->
            val list = parse(name)
            assertEquals(EmulatorScan.DISABLED, list.scans[emu])
            assertTrue(list.unitsOf(emu).isEmpty())
            assertEquals(GamesEmpty.DISABLED, view(list, emu).empty)
        }
    }

    @Test
    fun `a merge with no file before it only covers that emulator, the others have no list yet`() {
        val list = parse("games_no_old_file")
        assertTrue(list.covers("alpha"))
        assertFalse(list.covers("beta"))
        assertEquals(GamesEmpty.NO_LIST, view(list, "beta").empty)
        // The app start makes beta next, not alpha again.
        val plan = GamesScan.startUp(list, listOf("alpha", "beta"), perEmulator = true, nowSeconds = list.time + MINUTE)
        assertEquals(StartUpScan.PerEmulator(listOf("beta")), plan)
    }

    private fun view(list: GamesList, emulator: String): GamesPickerView {
        val state = GamesSnapshot(list, mapOf(emulator to null), emptyMap()).states().getValue(emulator)
        return GamesPickerView(GamesPicker(WatchedEmulator(emulator, "com.$emulator", null)), state)
    }

    /**
     * The header, then for each emulator of the config: whether the list covers it, what was found, its scan time
     * against the file's, its units, and the picker's empty reason; then the app start's plan five and fifteen
     * minutes after the file was written.
     */
    private fun describe(list: GamesList): String = buildString {
        appendLine("version=${list.version} time=${list.time}")
        CONFIG.forEach { emu ->
            val at = list.scannedAt(emu)?.let { if (it == list.time) "file" else "file${it - list.time}s" } ?: "-"
            val units = list.unitsOf(emu).joinToString { "${it.key}:${it.kind.word}:${it.bytes}" }.ifEmpty { "-" }
            appendLine("$emu covers=${list.covers(emu)} scan=${list.scans[emu]?.word ?: "-"} at=$at units=$units empty=${view(list, emu).empty ?: "-"}")
        }
        listOf(FIVE_MINUTES, FIFTEEN_MINUTES).forEach { after ->
            val plan = GamesScan.startUp(list, ENABLED, perEmulator = true, nowSeconds = list.time + after)
            appendLine("start +${after / MINUTE}m: $plan")
        }
        list.skipped.forEach { appendLine("skipped line ${it.number}: ${it.reason}") }
    }

    private fun parse(name: String): GamesList = requireNotNull(GamesListParser.parse(File("$INPUT/$name.txt").readText()))

    private companion object {
        const val INPUT = "src/test/resources/golden/savescript/games_merge"
        const val DIR = "savescript/games_merge"
        const val MINUTE = 60L
        const val FIVE_MINUTES = 5 * MINUTE
        const val FIFTEEN_MINUTES = 15 * MINUTE
        val CONFIG = listOf("alpha", "beta", "gamma", "delta")
        val ENABLED = listOf("alpha", "beta")
        val NAMES = listOf(
            "games_all", "games_one_merged", "games_not_enabled", "games_turned_off", "games_016_merged",
            "games_no_old_file", "games_second_merge",
        )
    }
}
