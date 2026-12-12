package jr.brian.thorsm.ui.performance

import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.script.ProcessSample
import jr.brian.thorsm.di.AppScope
import kotlinx.coroutines.CoroutineScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One [ScriptUsageMonitor] per script, made on first use and kept for the app's life, so Performance and the bottom
 * screen share one poll and the same readings. Each polls only while something collects it.
 */
@Singleton
class ScriptUsageMonitors(
    private val scope: CoroutineScope,
    /** A script's process reader by profile id, or null when the script has no process to read. */
    private val reader: (String) -> (suspend () -> Result<ProcessSample>)?,
) {
    @Inject
    constructor(repositories: ScriptRepositories, @AppScope scope: CoroutineScope) :
        this(scope, { id -> repositories.get(id).processStats?.let { reader -> reader::read } })

    private val made = mutableMapOf<String, ScriptUsageMonitor?>()

    /** [profileId]'s monitor; null when ThorSM can't tell the script's process. */
    fun get(profileId: String): ScriptUsageMonitor? = synchronized(made) {
        made.getOrPut(profileId) { reader(profileId)?.let { ScriptUsageMonitor(it, scope) } }
    }
}
