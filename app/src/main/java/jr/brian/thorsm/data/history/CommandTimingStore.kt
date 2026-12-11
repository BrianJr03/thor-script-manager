package jr.brian.thorsm.data.history

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import jr.brian.thorsm.data.settings.ProfileKeys
import jr.brian.thorsm.domain.CommandEstimate
import kotlinx.coroutines.flow.first

/**
 * How long one profile's commands took, the last [CommandEstimate.KEPT_RUNS] finished runs per command id, in DataStore.
 * One per profile, made by ScriptRepositories.
 */
class CommandTimingStore(private val store: DataStore<Preferences>, profileId: String) {
    private val key = ProfileKeys(profileId).commandTimes

    /** The kept durations of [commandId], oldest first. */
    suspend fun durationsMs(commandId: String): List<Long> =
        CommandTimingCodec.decode(store.data.first()[key].orEmpty())[commandId].orEmpty()

    /** The median of [commandId]'s kept runs, or null before any. */
    suspend fun estimateMs(commandId: String): Long? = CommandEstimate.medianMs(durationsMs(commandId))

    /** Keeps [durationMs] for [commandId]; a run under [CommandEstimate.MIN_RECORDED_MS] isn't kept. */
    suspend fun record(commandId: String, durationMs: Long) {
        if (durationMs < CommandEstimate.MIN_RECORDED_MS) return
        store.edit { prefs ->
            val all = CommandTimingCodec.decode(prefs[key].orEmpty())
            val updated = all + (commandId to CommandEstimate.recorded(all[commandId].orEmpty(), durationMs))
            prefs[key] = CommandTimingCodec.encode(updated)
        }
    }
}

/** One command per line: `COMMAND_ID<TAB>ms,ms,...`, oldest first. Broken lines and numbers are skipped. */
object CommandTimingCodec {
    private const val SEP = '\t'
    private const val LIST_SEP = ','

    fun encode(times: Map<String, List<Long>>): String = times
        .filterValues { it.isNotEmpty() }
        .entries.joinToString("\n") { (id, durations) -> "$id$SEP${durations.joinToString(LIST_SEP.toString())}" }

    fun decode(text: String): Map<String, List<Long>> = text.lineSequence().mapNotNull { line ->
        val parts = line.split(SEP)
        if (parts.size != 2 || parts[0].isBlank()) return@mapNotNull null
        val durations = parts[1].split(LIST_SEP).mapNotNull { it.toLongOrNull() }
        if (durations.isEmpty()) null else parts[0] to durations
    }.toMap()
}
