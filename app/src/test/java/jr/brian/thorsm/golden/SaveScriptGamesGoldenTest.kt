package jr.brian.thorsm.golden

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.games.GameNames
import jr.brian.thorsm.data.games.GamesListParser
import jr.brian.thorsm.data.games.GamesSnapshot
import jr.brian.thorsm.data.games.containerLabel
import jr.brian.thorsm.ui.tools.states
import org.junit.Test
import java.io.File

/**
 * A games list as SaveScript 0.1.5 writes it, with PC games from GameHub Lite and GameNative (keys and paths as seen on
 * a Thor) next to an older emulator's lines, parsed and pinned to a checked-in snapshot.
 */
class SaveScriptGamesGoldenTest {
    @Test
    fun `games list with PC containers`() {
        val parsed = requireNotNull(GamesListParser.parse(File(INPUT).readText()))
        val snapshot = buildString {
            appendLine("version=${parsed.version} time=${parsed.time}")
            parsed.scans.forEach { (emu, scan) -> appendLine("scan $emu ${scan.word}") }
            parsed.units.forEach { unit ->
                val pc = unit.pcLocation
                val where = pc?.let { "container=${it.container} path=${it.path} label=${label(containerLabel(it.container))}" }
                appendLine("${unit.emulator} | ${unit.key} | ${unit.kind.word} | ${unit.bytes} | ${unit.name} | ${where ?: "-"}")
            }
            parsed.skipped.forEach { appendLine("skipped line ${it.number}: ${it.reason}") }
        }
        Golden.check("savescript/games_pc.golden", snapshot)
    }

    /**
     * GameHub Lite's list from a Thor (2026-12-10): local containers named by their game, or their short id when every
     * name in them is a guess (#125). One line per container: its id, its label, and its games.
     */
    @Test
    fun `local containers on a Thor are told apart`() {
        Golden.check("savescript/games_gamehub_thor.golden", containers(THOR_INPUT, GAMEHUB))
    }

    /**
     * Names SaveScript fills in from Steam manifests and engine folders (save-script #76): a real name is never Guessed,
     * and a Steam container reads "Steam game · <name>" when one of its games has a name, else its app id.
     */
    @Test
    fun `real names from SaveScript`() {
        Golden.check("savescript/games_pc_names.golden", containers(NAMES_INPUT, GAMEHUB) + containers(NAMES_INPUT, GAMENATIVE))
    }

    /** One line per container of [emulator] in [input]: its id, its label, and its games (guessed ones marked). */
    private fun containers(input: String, emulator: String): String {
        val parsed = GameNames { null }.named(requireNotNull(GamesListParser.parse(File(input).readText())))
        val snapshot = GamesSnapshot(parsed, mapOf(emulator to null), emptyMap(), pcEmulators = setOf(emulator))
        val rows = snapshot.states().getValue(emulator).rows
        return buildString {
            rows.groupBy { it.container }.toSortedMap(compareBy { it }).forEach { (container, inside) ->
                val label = label(requireNotNull(inside.first().containerName))
                appendLine("$container | $label | ${inside.joinToString { if (it.guessed) "${it.label} (guessed)" else it.label }}")
            }
        }
    }

    /** A label as its string resource's name and arguments, or the raw text. */
    private fun label(text: UiText): String = when (text) {
        is UiText.Raw -> "raw(${text.text})"
        is UiText.Res -> {
            val name = R.string::class.java.fields.first { it.getInt(null) == text.id }.name
            if (text.args.isEmpty()) name else "$name${text.args}"
        }
        is UiText.Plural -> {
            val name = R.plurals::class.java.fields.first { it.getInt(null) == text.id }.name
            "$name(${text.count})${text.args}"
        }
    }

    private companion object {
        const val INPUT = "src/test/resources/golden/savescript/games_pc.txt"
        const val THOR_INPUT = "src/test/resources/golden/savescript/games_gamehub_thor.txt"
        const val GAMEHUB = "gamehub_lite"
        const val GAMENATIVE = "gamenative"
        const val NAMES_INPUT = "src/test/resources/golden/savescript/games_pc_names.txt"
    }
}
