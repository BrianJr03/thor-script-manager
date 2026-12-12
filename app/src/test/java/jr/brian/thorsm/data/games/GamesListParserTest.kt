package jr.brian.thorsm.data.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesListParserTest {
    private fun list(vararg lines: String): String = (listOf(HEADER) + lines).joinToString("\n") + "\n"

    private fun game(emu: String, key: String, kind: String, bytes: Long, mtime: Long, path: String, name: String = "-") =
        listOf("GAME", emu, key, kind, bytes, mtime, path, name).joinToString("\t")

    @Test
    fun `reads the header and one unit per line, in order`() {
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    game("ppsspp", "ULUS10041DATA00", "save", 4096, 1_765_000_000, "$PSP/ULUS10041DATA00"),
                    game("eden", "0100F2C0115B6000", "save", 1_048_576, 1_765_100_000, "$SWITCH/0100F2C0115B6000"),
                    game("eden", "_shared", "shared", 2048, 1_765_000_500, "$SWITCH/0000000000000000"),
                    game("aethersx2", "Mcd001.ps2", "card", 8_650_752, 1_764_000_000, "/storage/emulated/0/memcards/Mcd001.ps2"),
                ),
            ),
        )
        assertEquals(1_765_200_000L, parsed.time)
        assertEquals("0.2.0", parsed.version)
        assertEquals(listOf("ppsspp", "eden", "aethersx2"), parsed.emulators)
        assertEquals(listOf("0100F2C0115B6000", "_shared"), parsed.unitsOf("eden").map { it.key })
        val psp = parsed.unitsOf("ppsspp").single()
        assertEquals(GameUnit("ppsspp", "ULUS10041DATA00", GameKind.SAVE, 4096, 1_765_000_000, "$PSP/ULUS10041DATA00", null), psp)
        assertEquals(GameKind.CARD, parsed.unitsOf("aethersx2").single().kind)
        assertEquals(GameKind.SHARED, parsed.unitsOf("eden")[1].kind)
        assertTrue(parsed.skipped.isEmpty())
    }

    @Test
    fun `state lines with the save's key fold into it`() {
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    // The state comes first and is newer: the save still gives the path and name.
                    game("retroarch", "Pokemon Emerald (USA)", "state", 300, 1_765_000_900, "$RA/states/Pokemon Emerald (USA).state1"),
                    game("retroarch", "Pokemon Emerald (USA)", "save", 128, 1_765_000_100, "$RA/saves/Pokemon Emerald (USA).srm", "Emerald"),
                    game("retroarch", "Pokemon Emerald (USA)", "state", 200, 1_765_000_500, "$RA/states/Pokemon Emerald (USA).state2"),
                ),
            ),
        )
        val unit = parsed.units.single()
        assertEquals(GameKind.SAVE, unit.kind)
        assertEquals(628L, unit.bytes)
        assertEquals(1_765_000_900L, unit.mtime)
        assertEquals("$RA/saves/Pokemon Emerald (USA).srm", unit.path)
        assertEquals("Emerald", unit.name)
    }

    @Test
    fun `states folded in by SaveScript are one line already`() {
        val parsed = requireNotNull(
            GamesListParser.parse(list(game("ppsspp", "ULUS10041DATA00", "save", 9000, 1_765_000_000, "$PSP/ULUS10041DATA00"))),
        )
        assertEquals(9000L, parsed.units.single().bytes)
    }

    @Test
    fun `a game with only states is a state unit, and a state's name is used when the save has none`() {
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    game("retroarch", "Only States", "state", 10, 5, "$RA/states/Only States.state"),
                    game("ppsspp", "ULUS10041", "save", 1, 1, "$PSP/ULUS10041DATA00"),
                    game("ppsspp", "ULUS10041", "state", 1, 2, "$PSP/../PPSSPP_STATE/ULUS10041_1.00_0.ppst", "Daxter"),
                ),
            ),
        )
        assertEquals(GameKind.STATE, parsed.unitsOf("retroarch").single().kind)
        val psp = parsed.unitsOf("ppsspp").single()
        assertEquals(GameKind.SAVE, psp.kind)
        assertEquals("$PSP/ULUS10041DATA00", psp.path)
        assertEquals("Daxter", psp.name)
    }

    @Test
    fun `keys keep spaces, commas and quotes exactly, and the same key of two emulators is two units`() {
        val key = "Legend of Zelda, The - A Link to the Past (USA) [!] 'Rev 1'"
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    game("retroarch", key, "save", 8192, 1, "$RA/saves/$key.srm"),
                    game("retroarch_other", key, "save", 1, 1, "$RA/saves2/$key.srm"),
                    game("retroarch", "  padded  ", "save", 1, 1, "$RA/saves/  padded  .srm"),
                ),
            ),
        )
        assertEquals(listOf(key, "  padded  "), parsed.unitsOf("retroarch").map { it.key })
        assertEquals(listOf(key), parsed.unitsOf("retroarch_other").map { it.key })
    }

    @Test
    fun `the name is the rest of the line, and a dash or nothing leaves it to ThorSM`() {
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    game("a", "k1", "save", 1, 1, "/p/1", "Name\twith a tab"),
                    game("a", "k2", "save", 1, 1, "/p/2", "-"),
                    game("a", "k3", "save", 1, 1, "/p/3", ""),
                    game("a", "k4", "save", 1, 1, "/p/4", "  ポケモン  "),
                ),
            ),
        )
        assertEquals(listOf("Name\twith a tab", null, null, "ポケモン"), parsed.units.map { it.name })
    }

    @Test
    fun `bad lines are skipped with their line numbers and reasons`() {
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    game("ok", "good", "save", 1, 1, "/p/good"),
                    "GAME\tok\tshort\tsave\t1",
                    game("bad id", "k", "save", 1, 1, "/p"),
                    game("..", "k", "save", 1, 1, "/p"),
                    game("ok", "", "save", 1, 1, "/p"),
                    game("ok", "a|b", "save", 1, 1, "/p"),
                    game("ok", "k", "folder", 1, 1, "/p"),
                    "GAME\tok\tk\tsave\t-1\t1\t/p\t-",
                    "GAME\tok\tk\tsave\t1\tyesterday\t/p\t-",
                    game("ok", "k", "save", 1, 1, "relative/path"),
                    "EMU\tok\tfuture line type",
                    "",
                    "   ",
                    game("ok", "also good", "save", 2, 1_765_000_000, "/p/also"),
                ),
            ),
        )
        assertEquals(listOf("good", "also good"), parsed.units.map { it.key })
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 12), parsed.skipped.map { it.number })
        assertTrue(parsed.skipped.all { it.reason.isNotBlank() })
    }

    @Test
    fun `EMU lines say what SaveScript found, and an emulator with only an EMU line is listed`() {
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    "EMU\tppsspp\tscanned",
                    "EMU\tmelonds\tno_folder",
                    "EMU\tazahar\tnot_installed\tfields for later",
                    "EMU\tdolphin\tdisabled",
                    game("ppsspp", "ULUS10041DATA00", "save", 1, 1, "$PSP/ULUS10041DATA00"),
                    game("retroarch", "Emerald", "save", 1, 1, "$RA/saves/Emerald.srm"),
                    "EMU\tbad id\tscanned",
                    "EMU\tppsspp\tsleeping",
                    "EMU\tppsspp",
                ),
            ),
        )
        assertEquals(
            mapOf(
                "ppsspp" to EmulatorScan.SCANNED,
                "melonds" to EmulatorScan.NO_FOLDER,
                "azahar" to EmulatorScan.NOT_INSTALLED,
                "dolphin" to EmulatorScan.DISABLED,
            ),
            parsed.scans,
        )
        assertEquals(listOf("ppsspp", "melonds", "azahar", "dolphin", "retroarch"), parsed.emulators)
        assertEquals(listOf(8, 9, 10), parsed.skipped.map { it.number })
        // Without EMU lines (SaveScript before them), nothing is known about what was found.
        assertTrue(requireNotNull(GamesListParser.parse(list(game("a", "k", "save", 1, 1, "/p")))).scans.isEmpty())
    }

    @Test
    fun `an EMU line's 4th field is when that emulator was scanned, and 3-field lines still read`() {
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    // SaveScript 0.1.7: each emulator its own time, older than the list's after a merge.
                    "EMU\tdroiddeck\tscanned\t1765199000",
                    "EMU\tppsspp\tscanned\t1765100000.25\tlater field",
                    // 0.1.6 and older: no time.
                    "EMU\tmelonds\tno_folder",
                    // Not a time: the line still counts, without one.
                    "EMU\tazahar\tnot_installed\tsoon",
                    game("ppsspp", "ULUS10041DATA00", "save", 1, 1, "$PSP/ULUS10041DATA00"),
                ),
            ),
        )
        assertTrue(parsed.skipped.isEmpty())
        assertEquals(mapOf("droiddeck" to 1_765_199_000L, "ppsspp" to 1_765_100_000L), parsed.scanTimes)
        assertEquals(EmulatorScan.NOT_INSTALLED, parsed.scans["azahar"])
        assertEquals(1_765_199_000L, parsed.scannedAt("droiddeck"))
        // Without its own time, the list's.
        assertEquals(1_765_200_000L, parsed.scannedAt("melonds"))
        assertEquals(1_765_200_000L, parsed.scannedAt("azahar"))
        // Not in the list at all (it was made for other emulators only).
        assertFalse(parsed.covers("dolphin"))
        assertNull(parsed.scannedAt("dolphin"))
        assertTrue(parsed.covers("ppsspp"))
    }

    @Test
    fun `a list without EMU lines covers every emulator, at the list's time`() {
        val parsed = requireNotNull(GamesListParser.parse(list(game("ppsspp", "ULUS10041DATA00", "save", 1, 1, "$PSP/ULUS10041DATA00"))))
        assertTrue(parsed.covers("dolphin"))
        assertEquals(1_765_200_000L, parsed.scannedAt("dolphin"))
    }

    @Test
    fun `SaveScript's own layout reads as intended`() {
        // As save-script PR #38 writes it: each emulator's EMU line before its GAME lines, states on their own lines
        // under the save's key (the shared data's too), names it found itself, and dashes for the rest.
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    "EMU\tdolphin\tscanned",
                    game("dolphin", "_shared", "shared", 4096, 100, "$GC/_shared"),
                    game("dolphin", "_shared", "state", 1000, 300, "$GC/StateSaves/_shared"),
                    game("dolphin", "GALE01", "save", 16384, 200, "$GC/GALE01.gci", "Super Smash Bros. Melee"),
                    game("dolphin", "GALE01", "state", 9000, 250, "$GC/StateSaves/GALE01.s01"),
                    game("dolphin", "GMSJ01", "save", 8192, 150, "$GC/GMSJ01.gci"),
                    "EMU\teden\tscanned",
                    game("eden", "0100F2C0115B6000", "save", 1_048_576, 400, "$SWITCH/0100F2C0115B6000"),
                    "EMU\tppsspp_free\tdisabled",
                    "EMU\tazaharplus\tno_folder",
                ),
            ),
        )
        assertTrue(parsed.skipped.isEmpty())
        val shared = parsed.unitsOf("dolphin").first()
        assertEquals(GameKind.SHARED, shared.kind)
        assertEquals(5096L, shared.bytes)
        assertEquals(300L, shared.mtime)
        assertEquals("$GC/_shared", shared.path)
        val melee = parsed.unitsOf("dolphin")[1]
        assertEquals(GameKind.SAVE, melee.kind)
        assertEquals(25384L, melee.bytes)
        assertEquals("Super Smash Bros. Melee", melee.name)
        // A Japanese GameCube save and a Switch save come without names: the screens show their ids.
        assertNull(parsed.unitsOf("dolphin")[2].name)
        assertNull(parsed.unitsOf("eden").single().name)
        assertEquals(EmulatorScan.DISABLED, parsed.scans["ppsspp_free"])
        assertEquals(listOf("dolphin", "eden", "ppsspp_free", "azaharplus"), parsed.emulators)
    }

    @Test
    fun `fractional times are cut to whole seconds, and CRLF and a byte order mark are fine`() {
        val text = "﻿$HEADER\r\n" + "GAME\tdolphin\tGALE01\tsave\t16384\t1765000000.75\t/p/GALE01.gci\t-\r\n"
        val parsed = requireNotNull(GamesListParser.parse(text))
        assertEquals(1_765_000_000L, parsed.units.single().mtime)
        assertEquals("/p/GALE01.gci", parsed.units.single().path)
    }

    @Test
    fun `a file without a GAMES header is not a games list`() {
        assertNull(GamesListParser.parse(""))
        assertNull(GamesListParser.parse("SNAP retroarch 20261209-101500 1765 100 2 0.1.2 0\n"))
        assertNull(GamesListParser.parse("GAMES\tsoon\t0.2.0\n"))
        assertNull(GamesListParser.parse("GAMES\t1765200000\n"))
        assertNull(GamesListParser.parse(game("a", "k", "save", 1, 1, "/p") + "\n"))
        // A header alone is an empty list, not an error.
        assertEquals(emptyList<GameUnit>(), GamesListParser.parse("$HEADER\n")?.units)
    }

    @Test
    fun `a key SaveScript can hold has no bar, tab or line break`() {
        assertTrue(GamesListParser.isValidKey("Kirby's Adventure, \"Rev A\""))
        listOf("", "a|b", "a\tb", "a\nb", "a\rb").forEach { assertTrue(it, !GamesListParser.isValidKey(it)) }
    }

    @Test
    fun `pc lines keep their container in the key`() {
        val parsed = requireNotNull(
            GamesListParser.parse(
                list(
                    game("gamehub_lite", "virtual_containers/7281:AppData/Roaming/Balatro", "pc", 31_744, 1_765_150_000, "$GH/Balatro", "Balatro"),
                    game("gamehub_lite", "containers/0:AppData/Roaming/Balatro", "pc", 27_648, 1_765_100_000, "$GH/0/Balatro", "Balatro"),
                    game("ppsspp", "ULUS10041", "save", 4096, 1_765_000_000, "$PSP/ULUS10041DATA00"),
                ),
            ),
        )
        val units = parsed.unitsOf("gamehub_lite")
        assertEquals(listOf(GameKind.PC, GameKind.PC), units.map { it.kind })
        assertEquals(listOf("virtual_containers/7281", "containers/0"), units.map { it.pcLocation?.container })
        assertEquals(setOf("AppData/Roaming/Balatro"), units.map { it.pcLocation?.path }.toSet())
        assertNull(parsed.unitsOf("ppsspp").single().pcLocation)
        assertTrue(parsed.skipped.isEmpty())
    }

    @Test
    fun `a pc line without a container is skipped`() {
        val parsed = requireNotNull(GamesListParser.parse(list(game("gamenative", "Balatro", "pc", 1, 1, "/p"))))
        assertTrue(parsed.units.isEmpty())
        assertEquals(listOf(SkippedLine(2, "pc key 'Balatro' without a container")), parsed.skipped)
    }

    private companion object {
        const val HEADER = "GAMES\t1765200000\t0.2.0"
        const val PSP = "/storage/emulated/0/PSP/SAVEDATA"
        const val SWITCH = "/storage/emulated/0/Android/data/dev.eden.eden_emulator/files/nand/user/save/0000000000000000/1"
        const val RA = "/storage/emulated/0/RetroArch"
        const val GH = "/data/data/gamehub.lite/files/usr/home/virtual_containers/7281/drive_c/users/steamuser/AppData/Roaming"
        const val GC = "/storage/emulated/0/Android/data/org.dolphinemu.dolphinemu/files/GC"
    }
}
