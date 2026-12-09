package jr.brian.thorsm.data.history

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.domain.RunRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The commands the app ran, newest last, in DataStore. Used to tell which version ran last without root. */
@Singleton
class RunHistoryStore @Inject constructor(private val store: DataStore<Preferences>) {

    val records: Flow<List<RunRecord>> = store.data.map { RunHistoryCodec.decode(it[KEY].orEmpty()) }

    suspend fun add(record: RunRecord) {
        store.edit { prefs ->
            val list = RunHistoryCodec.decode(prefs[KEY].orEmpty()) + record
            prefs[KEY] = RunHistoryCodec.encode(list.takeLast(MAX_RECORDS))
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("run_history")
        const val MAX_RECORDS = 100
    }
}

/**
 * One record per line: `folder<TAB>COMMAND<TAB>epochMillis<TAB>1|0`, where COMMAND is the command's id (`START_PLUS`).
 * Unknown or broken lines are skipped.
 */
object RunHistoryCodec {
    private const val SEP = '\t'

    fun encode(records: List<RunRecord>): String = records.joinToString("\n") {
        listOf(it.folderName, it.command.id, it.timeMillis, if (it.viaRoot) 1 else 0).joinToString(SEP.toString())
    }

    /** Commands are looked up by id in [profile]. */
    fun decode(text: String, profile: ScriptProfile = AynRamScriptProfile): List<RunRecord> =
        text.lineSequence().mapNotNull { line ->
            val parts = line.split(SEP)
            if (parts.size != 4) return@mapNotNull null
            val command = profile.command(parts[1]) ?: return@mapNotNull null
            val time = parts[2].toLongOrNull() ?: return@mapNotNull null
            RunRecord(parts[0], command, time, parts[3] == "1")
        }.toList()
}
