package jr.brian.thorsm.data.code

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText

/** One line of a script with its plain-language explanation. */
data class CodeLine(
    val number: Int,
    val code: String,
    /** What this line does, then what it touches in the system, then the author's note on it. */
    val explanation: List<UiText>,
    /** The function the line is in, if any, with what that function is for. */
    val context: UiText?,
    val function: String?,
)

/**
 * Explains AynRamScript's shell files line by line, for any version: shell patterns (assignments, if, case, loops,
 * function definitions and calls, writes), what a line touches in the system (drop_caches, memory blocks, /proc files),
 * and the function it belongs to, from a curated list of the script's functions and settings or else the author's own
 * comment above it. Pure Kotlin; the text is resource ids plus raw script text.
 */
class ShellExplainer {

    fun explain(text: String): List<CodeLine> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n').let {
            if (it.lastOrNull()?.isEmpty() == true) it.dropLast(1) else it
        }
        val functions = findFunctions(lines)
        return lines.mapIndexed { i, line ->
            val function = functions.firstOrNull { i in it.range }
            CodeLine(
                number = i + 1,
                code = line,
                explanation = explainLine(line, function),
                context = function?.takeIf { i != it.range.first }?.let(::functionContext),
                function = function?.name,
            )
        }
    }

    /** A function: its name, the lines from `name() {` to its closing `}`, and the comment right above it. */
    data class Function(val name: String, val range: IntRange, val doc: String)

    fun findFunctions(lines: List<String>): List<Function> {
        val result = mutableListOf<Function>()
        var i = 0
        while (i < lines.size) {
            val m = FUNCTION_START.find(lines[i])
            if (m == null) {
                i++
                continue
            }
            val name = m.groupValues[1]
            val end = if (ONE_LINE_BODY.containsMatchIn(lines[i])) {
                i
            } else {
                (i + 1 until lines.size).firstOrNull { lines[it].trimEnd() == "}" } ?: i
            }
            result += Function(name, i..end, docAbove(lines, i))
            i = end + 1
        }
        return result
    }

    /** The comment block right above line [index], without section rulers, joined into one paragraph. */
    private fun docAbove(lines: List<String>, index: Int): String {
        val doc = mutableListOf<String>()
        var j = index - 1
        while (j >= 0 && lines[j].trimStart().startsWith("#") && !SECTION.containsMatchIn(lines[j])) {
            doc.add(0, lines[j].trimStart().removePrefix("#").trim())
            j--
        }
        return doc.filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun functionContext(function: Function): UiText {
        val known = FUNCTIONS[function.name]
        return when {
            known != null -> UiText.Res(R.string.code_ctx_known, listOf(function.name, UiText.Res(known)))
            function.doc.isNotEmpty() -> UiText.Res(R.string.code_ctx_doc, listOf(function.name, UiText.Raw(function.doc)))
            else -> UiText.Res(R.string.code_ctx_plain, listOf(function.name))
        }
    }

    fun explainLine(raw: String, function: Function?): List<UiText> {
        val line = raw.trim()
        val (code, note) = splitComment(line)
        val result = mutableListOf<UiText>()
        result += primary(line, code, function)
        result += domainNotes(code)
        if (note != null && code.isNotEmpty()) result += UiText.Res(R.string.code_author_note, listOf(UiText.Raw(note)))
        return result.distinct()
    }

    private fun primary(line: String, code: String, function: Function?): UiText {
        SECTION.find(line)?.let { return UiText.Res(R.string.code_section, listOf(it.groupValues[1], UiText.Raw(it.groupValues[2].trim()))) }
        return when {
            line.isEmpty() -> UiText.Res(R.string.code_blank)
            line.startsWith("#!") -> UiText.Res(R.string.code_shebang)
            code.isEmpty() -> UiText.Res(R.string.code_comment)
            else -> statement(code, function)
        }
    }

    private fun statement(code: String, function: Function?): UiText {
        FUNCTION_START.find(code)?.let { m ->
            val name = m.groupValues[1]
            val known = FUNCTIONS[name]
            val oneLine = ONE_LINE_BODY.containsMatchIn(code)
            return when {
                known != null && oneLine -> UiText.Res(R.string.code_function_one_line_known, listOf(name, UiText.Res(known)))
                known != null -> UiText.Res(R.string.code_function_known, listOf(name, UiText.Res(known)))
                oneLine -> UiText.Res(R.string.code_function_one_line, listOf(name))
                else -> UiText.Res(R.string.code_function, listOf(name))
            }
        }
        if (code == "}") {
            return if (function != null) UiText.Res(R.string.code_function_end, listOf(function.name)) else UiText.Res(R.string.code_block_end)
        }
        firstWord(code).let { word ->
            when (word) {
                "if" -> return UiText.Res(R.string.code_if, listOf(conditionOf(code, "if")))
                "elif" -> return UiText.Res(R.string.code_elif, listOf(conditionOf(code, "elif")))
                "else" -> return UiText.Res(R.string.code_else)
                "fi" -> return UiText.Res(R.string.code_fi)
                "case" -> return UiText.Res(R.string.code_case, listOf(UiText.Raw(code.removePrefix("case").substringBeforeLast(" in").trim())))
                "esac" -> return UiText.Res(R.string.code_esac)
                "while", "until" -> return loop(code, word)
                "for" -> return UiText.Res(R.string.code_for, listOf(UiText.Raw(FOR_VAR.find(code)?.groupValues?.get(1) ?: "")))
                "done" -> return DONE_INPUT.find(code)?.let { UiText.Res(R.string.code_done_input, listOf(UiText.Raw(it.groupValues[1]))) }
                    ?: UiText.Res(R.string.code_done)
                "return" -> return UiText.Res(R.string.code_return)
                "exit" -> return UiText.Res(R.string.code_exit)
                "trap" -> return UiText.Res(R.string.code_trap)
                "." -> return UiText.Res(R.string.code_source)
                "log" -> return UiText.Res(R.string.code_log)
                "say" -> return UiText.Res(R.string.code_say)
                "local" -> return UiText.Res(R.string.code_local)
                "umask" -> return UiText.Res(R.string.code_umask)
                "set" -> return UiText.Res(R.string.code_set_args)
                "shift" -> return UiText.Res(R.string.code_shift)
                "sleep", "nap" -> return UiText.Res(R.string.code_sleep)
                "kill" -> return UiText.Res(R.string.code_kill)
                "pkill" -> return UiText.Res(R.string.code_pkill)
                "sync" -> return UiText.Res(R.string.code_sync)
                "cp" -> return UiText.Res(R.string.code_cp)
                "mv" -> return UiText.Res(R.string.code_mv)
                "rm" -> return UiText.Res(R.string.code_rm)
                "mkdir" -> return UiText.Res(R.string.code_mkdir)
                "chmod" -> return UiText.Res(R.string.code_chmod)
                "read" -> return UiText.Res(R.string.code_read)
                "sh" -> return UiText.Res(R.string.code_sh)
                "printf", "echo" -> if (!code.contains(">")) return UiText.Res(R.string.code_echo)
            }
            if (code.endsWith(";;") && !code.contains(")")) return UiText.Res(R.string.code_case_end)
            CASE_BRANCH.find(code)?.let { return UiText.Res(R.string.code_case_branch, listOf(UiText.Raw(it.groupValues[1].trim()))) }
            ASSIGNMENT.find(code)?.let { return assignment(code, it.groupValues[1]) }
            FUNCTIONS[word]?.let { return UiText.Res(R.string.code_call_known, listOf(word, UiText.Res(it))) }
            if (WRITE.containsMatchIn(code)) return UiText.Res(R.string.code_write)
            COMMANDS[word]?.let { return UiText.Res(it) }
        }
        return UiText.Res(R.string.code_command)
    }

    private fun loop(code: String, word: String): UiText = when {
        code.contains("read") -> UiText.Res(R.string.code_while_read)
        word == "until" -> UiText.Res(R.string.code_until, listOf(conditionOf(code, "until")))
        else -> UiText.Res(R.string.code_while, listOf(conditionOf(code, "while")))
    }

    private fun assignment(code: String, name: String): UiText {
        VARIABLES[name]?.let { return UiText.Res(R.string.code_assign_known, listOf(name, UiText.Res(it))) }
        val names = ASSIGNMENT_ALL.findAll(code).map { it.groupValues[1] }.distinct().toList()
        return if (names.size > 1) {
            UiText.Res(R.string.code_assign_many, listOf(names.joinToString()))
        } else if (name.all { it.isUpperCase() || it == '_' || it.isDigit() }) {
            UiText.Res(R.string.code_assign_setting, listOf(name))
        } else {
            UiText.Res(R.string.code_assign, listOf(name))
        }
    }

    /** The condition after `if`/`elif`/`while`, as written, without `; then` / `; do`. */
    private fun conditionOf(code: String, keyword: String): UiText =
        UiText.Raw(code.removePrefix(keyword).trim().removeSuffix("then").removeSuffix("do").trim().removeSuffix(";").trim())

    private fun domainNotes(code: String): List<UiText> = DOMAIN.filter { (pattern, _) -> pattern.containsMatchIn(code) }
        .map { (_, res) -> UiText.Res(res) }
        .distinct()

    /** Splits `code  # note` at a `#` that starts a comment (after whitespace, outside quotes and `${...}`). */
    fun splitComment(line: String): Pair<String, String?> {
        if (line.startsWith("#")) return "" to line.removePrefix("#").trim()
        var single = false
        var double = false
        var braces = 0
        for (i in line.indices) {
            when (line[i]) {
                '\'' -> if (!double) single = !single
                '"' -> if (!single) double = !double
                '{' -> if (i > 0 && line[i - 1] == '$') braces++
                '}' -> if (braces > 0) braces--
                '#' -> if (!single && !double && braces == 0 && i > 0 && line[i - 1].isWhitespace()) {
                    return line.substring(0, i).trimEnd() to line.substring(i + 1).trim()
                }
            }
        }
        return line to null
    }

    private fun firstWord(code: String): String = code.trimStart('{', ' ').split(' ', ';', '\t').firstOrNull().orEmpty()

    companion object {
        private val FUNCTION_START = Regex("""^\s*([A-Za-z_][A-Za-z0-9_]*)\s*\(\)\s*\{""")
        private val ONE_LINE_BODY = Regex("""\(\)\s*\{.*\}\s*(#.*)?$""")
        private val SECTION = Regex("""^#\s*-{2,}\s*(\d+)\.\s*([^-]+)-*""")
        private val ASSIGNMENT = Regex("""^([A-Za-z_][A-Za-z0-9_]*)=""")
        private val ASSIGNMENT_ALL = Regex("""(?:^|[;\s])([A-Za-z_][A-Za-z0-9_]*)=""")
        private val CASE_BRANCH = Regex("""^([^()]+?)\)(\s|$)""")
        private val FOR_VAR = Regex("""^for\s+(\w+)""")
        private val DONE_INPUT = Regex("""^done\s*<\s*"?([^"\s]+)"?""")
        private val WRITE = Regex("""(^|[^2&])>{1,2}\s*"?[$/\w]""")

        private val FUNCTIONS: Map<String, Int> = mapOf(
            // dropcache_body.sh
            "nap" to R.string.code_fn_nap,
            "dropnow" to R.string.code_fn_dropnow,
            "dropall" to R.string.code_fn_dropall,
            "stamp" to R.string.code_fn_stamp,
            "findapp" to R.string.code_fn_findapp,
            "app_cached" to R.string.code_fn_app_cached,
            "log" to R.string.code_fn_log,
            "is_our_copy" to R.string.code_fn_is_our_copy,
            "read_memory" to R.string.code_fn_read_memory,
            "read_ram" to R.string.code_fn_read_ram,
            "read_pressure" to R.string.code_fn_read_pressure,
            "read_io_pressure" to R.string.code_fn_read_io_pressure,
            "read_zones" to R.string.code_fn_read_zones,
            "log_lmkd_line" to R.string.code_fn_log_lmkd_line,
            "count_offline_blocks" to R.string.code_fn_count_offline_blocks,
            "is_number" to R.string.code_fn_is_number,
            "read_config" to R.string.code_fn_read_config,
            "decide" to R.string.code_fn_decide,
            "drop_cache" to R.string.code_fn_drop_cache,
            "online_parked_blocks" to R.string.code_fn_online_parked_blocks,
            "move_movable_blocks" to R.string.code_fn_move_movable_blocks,
            "plus_now" to R.string.code_fn_plus_now,
            "find_restore_blocks" to R.string.code_fn_find_restore_blocks,
            "restore_blocks" to R.string.code_fn_restore_blocks,
            "restore_now" to R.string.code_fn_restore_now,
            "heartbeat" to R.string.code_fn_heartbeat,
            "take_lock" to R.string.code_fn_take_lock,
            "main" to R.string.code_fn_main,
            // dropcache_ctl.sh
            "say" to R.string.code_fn_say,
            "running" to R.string.code_fn_running,
            "stop_running" to R.string.code_fn_stop_running,
            "install_files" to R.string.code_fn_install_files,
            "saved_mode" to R.string.code_fn_saved_mode,
            "autostart_state" to R.string.code_fn_autostart_state,
            "remove_boot_line" to R.string.code_fn_remove_boot_line,
            "add_boot_line" to R.string.code_fn_add_boot_line,
            "cmd_start" to R.string.code_fn_cmd_start,
            "cmd_stop" to R.string.code_fn_cmd_stop,
            "cmd_report" to R.string.code_fn_cmd_report,
            "cmd_apps" to R.string.code_fn_cmd_apps,
            "cmd_autostart" to R.string.code_fn_cmd_autostart,
            "cmd_uninstall" to R.string.code_fn_cmd_uninstall,
            // dropcache_tuning.sh
            "tune" to R.string.code_fn_tune,
        )

        private val VARIABLES: Map<String, Int> = mapOf(
            "VERSION" to R.string.code_var_version,
            "TUNING" to R.string.code_var_tuning,
            "APPS" to R.string.code_var_apps,
            "CACHED_ADJ" to R.string.code_var_cached_adj,
            "PLUS" to R.string.code_var_plus,
            "PLUS_ZONE" to R.string.code_var_plus_zone,
            "PLUS_RESTORE" to R.string.code_var_plus_restore,
            "WAKE_GAP" to R.string.code_var_wake_gap,
            "RESTORE_EVERY" to R.string.code_var_restore_every,
            "HIGH_KB" to R.string.code_var_high,
            "CAP_KB" to R.string.code_var_cap,
            "LOW_KB" to R.string.code_var_low,
            "LOW_NEW_KB" to R.string.code_var_low_new,
            "FLOOR_KB" to R.string.code_var_floor,
            "FLOOR_NEW_KB" to R.string.code_var_floor_new,
            "POLL" to R.string.code_var_poll,
            "FAST_POLL" to R.string.code_var_fast_poll,
            "IDLE_POLL" to R.string.code_var_idle_poll,
            "RECHECK" to R.string.code_var_recheck,
            "LOW_GAP" to R.string.code_var_low_gap,
            "FALLBACK" to R.string.code_var_fallback,
            "HEARTBEAT" to R.string.code_var_heartbeat,
            "LOGMAX" to R.string.code_var_logmax,
            "REREAD_KB" to R.string.code_var_reread,
            "DIR" to R.string.code_var_dir,
            "LOG" to R.string.code_var_log,
            "STOP" to R.string.code_var_stop,
            "LOCKD" to R.string.code_var_lockd,
            "CONF" to R.string.code_var_conf,
            "DROPF" to R.string.code_var_dropf,
            "MEMSYS" to R.string.code_var_memsys,
            "BOOTF" to R.string.code_var_bootf,
            "STATUS" to R.string.code_var_status,
            "MODEF" to R.string.code_var_modef,
            "HERE" to R.string.code_var_here,
        )

        private val COMMANDS: Map<String, Int> = mapOf(
            "grep" to R.string.code_cmd_grep,
            "sed" to R.string.code_cmd_sed,
            "tail" to R.string.code_cmd_tail,
            "cat" to R.string.code_cmd_cat,
            "pm" to R.string.code_cmd_pm,
            "dumpsys" to R.string.code_cmd_dumpsys,
            "getprop" to R.string.code_cmd_getprop,
            "pidof" to R.string.code_cmd_pidof,
            "date" to R.string.code_cmd_date,
            "wc" to R.string.code_cmd_wc,
            "timeout" to R.string.code_cmd_timeout,
            "ls" to R.string.code_cmd_ls,
            "tr" to R.string.code_cmd_tr,
            "[" to R.string.code_cmd_test,
        )

        /** What a line touches in the system. */
        private val DOMAIN: List<Pair<Regex, Int>> = listOf(
            Regex("""drop_caches|DROPF|dropnow""") to R.string.code_dom_drop_caches,
            Regex("""compact_memory|COMPACTF""") to R.string.code_dom_compact,
            Regex("""MemFree|MEMINFO|/proc/meminfo""") to R.string.code_dom_meminfo,
            Regex("""Active\(file\)|Inactive\(file\)""") to R.string.code_dom_file_cache,
            Regex("""PSIF|/proc/pressure/memory|psi_""") to R.string.code_dom_psi,
            Regex("""IOPSIF|/proc/pressure/io""") to R.string.code_dom_io_psi,
            Regex("""ZONEF|zoneinfo""") to R.string.code_dom_zones,
            Regex("""online_kernel""") to R.string.code_dom_online_kernel,
            Regex("""online_movable""") to R.string.code_dom_online_movable,
            Regex("""echo offline""") to R.string.code_dom_offline,
            Regex("""valid_zones""") to R.string.code_dom_valid_zones,
            Regex("""MEMSYS|/sys/devices/system/memory""") to R.string.code_dom_memory_blocks,
            Regex("""oom_score_adj""") to R.string.code_dom_oom_adj,
            Regex("""pidof""") to R.string.code_dom_pidof,
            Regex("""BOOTF|boot_start""") to R.string.code_dom_boot,
            Regex("""LOCKD|dropcache\.lock""") to R.string.code_dom_lock,
            Regex("""\bSTOP\b|dropcache_stop""") to R.string.code_dom_stop_file,
            Regex("""lmkd|PERFCONF|perfconfigstore""") to R.string.code_dom_lmkd,
            Regex("""/data/local/tmp""") to R.string.code_dom_data_local_tmp,
        )
    }
}
