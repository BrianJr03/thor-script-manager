package jr.brian.thorsm.data.meminfo

import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The live memory strip's readings. One poller for the whole app, whatever script is selected. */
@Singleton
class MemoryMonitor @Inject constructor(
    private val reader: MemInfoReader,
    settings: SettingsStore,
    @param:AppScope scope: CoroutineScope,
) {
    private val _memory = MutableStateFlow<List<MemInfo>>(emptyList())

    /** Recent /proc/meminfo readings, oldest first, sampled while anything collects this flow. */
    val memory: StateFlow<List<MemInfo>> = _memory.asStateFlow()

    init {
        scope.launch {
            combine(
                _memory.subscriptionCount.map { it > 0 }.distinctUntilChanged(),
                settings.settings.map { it.livePollSeconds }.distinctUntilChanged(),
            ) { watched, seconds -> watched to seconds }.collectLatest { (watched, seconds) ->
                while (watched) {
                    reader.read()?.let { reading -> _memory.update { (it + reading).takeLast(SAMPLES) } }
                    delay(seconds * MILLIS_PER_SECOND)
                }
            }
        }
    }

    private companion object {
        const val SAMPLES = 120
        const val MILLIS_PER_SECOND = 1_000L
    }
}
