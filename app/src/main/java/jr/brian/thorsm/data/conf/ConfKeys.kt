package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.profile.ConfKey
import jr.brian.thorsm.data.profile.ConfKeyType

/**
 * [key] as the script reads it: [value] from the settings text (trimmed), or [ConfKey.default] when no line sets it
 * ([inFile] false). A value set by hand that the script doesn't take shows as it is ([valid] false) and stays in the
 * file until another value is chosen.
 */
data class ConfKeyValue(val key: ConfKey, val value: String, val inFile: Boolean) {
    val valid: Boolean get() = ConfKeys.isValid(key.type, value)

    /** The values offered: [value] too when it is a valid number that isn't one of the choices. */
    val choices: List<String> get() = ConfKeys.choices(key.type, value)
}

/** Reads and writes the generic [ConfKey] settings of a settings file; every write goes through [ConfEditor.withValue]. */
object ConfKeys {
    /**
     * The [keys] the version knows (its settings text [settings] or its [example] mentions them), with their values.
     * The script reads [settings]; without it, nothing is known and the list is empty.
     */
    fun read(settings: String?, example: String?, keys: List<ConfKey>): List<ConfKeyValue> {
        if (settings == null) return emptyList()
        return keys.filter { mentions(settings, it.key) || (example != null && mentions(example, it.key)) }.map { key ->
            val raw = ConfEditor.value(settings, key.key)?.trim()
            ConfKeyValue(key, raw ?: key.default, inFile = raw != null)
        }
    }

    /** Whether [value] is one the script takes for [type]. */
    fun isValid(type: ConfKeyType, value: String): Boolean = when (type) {
        is ConfKeyType.Toggle -> value == type.on || value == type.off
        is ConfKeyType.Choice -> value in type.values
        // Digits only, like SaveScript's conf_int: no sign, no blanks.
        is ConfKeyType.Number -> value.all(Char::isDigit) && value.toIntOrNull()?.let { it in type.min..type.max } == true
    }

    /** Every value [type] offers, in order. */
    fun values(type: ConfKeyType): List<String> = when (type) {
        is ConfKeyType.Toggle -> listOf(type.on, type.off)
        is ConfKeyType.Choice -> type.values
        is ConfKeyType.Number -> type.choices.map(Int::toString)
    }

    /** [values], plus [current] in its place among the numbers when it is a valid number set by hand. */
    fun choices(type: ConfKeyType, current: String): List<String> {
        if (type !is ConfKeyType.Number || !isValid(type, current)) return values(type)
        return (type.choices + current.toInt()).distinct().sorted().map(Int::toString)
    }

    /** [conf] with [key] set to [value], keeping every other line. Fails on a value the script wouldn't take. */
    fun withValue(conf: String, key: ConfKey, value: String): String {
        require(isValid(key.type, value)) { "'$value' is not a value of ${key.key}" }
        return ConfEditor.withValue(conf, key.key, value)
    }

    /** [text] has a `KEY=` line for [key], or a `#KEY=` one (the example's way of naming a setting it leaves off). */
    fun mentions(text: String, key: String): Boolean =
        Regex("""^[ \t]*#?[ \t]*${Regex.escape(key)}[ \t]*=""", RegexOption.MULTILINE).containsMatchIn(text)
}
