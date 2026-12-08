package jr.brian.thorsm.data.meminfo

import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Reads /proc/meminfo, which any app can read. */
@Singleton
class MemInfoReader @Inject constructor(@param:IoDispatcher private val io: CoroutineDispatcher) {
    suspend fun read(): MemInfo? = withContext(io) {
        runCatching { MemInfo.parse(File(PROC_MEMINFO).readText(), System.currentTimeMillis()) }
            .onFailure { AppLog.w(TAG, it) { "cannot read $PROC_MEMINFO" } }
            .getOrNull()
    }

    private companion object {
        const val TAG = "MemInfoReader"
        const val PROC_MEMINFO = "/proc/meminfo"
    }
}
