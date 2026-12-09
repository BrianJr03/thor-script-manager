package jr.brian.thorsm.data.games

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs something at most once per version folder for the app's run, however many callers ask at once: they take turns,
 * and the ones after the first find it done. Nothing runs while [ready] says no (no root), and the folder stays open
 * for a later call. A run that is cancelled or fails leaves it open too; only a finished run counts.
 */
class OncePerFolder(private val ready: suspend () -> Boolean) {
    private val mutex = Mutex()
    private val done = mutableSetOf<String>()

    /** [block]'s result when it ran for [folder] now; null when it already had, or [ready] said no. */
    suspend fun <T> run(folder: String, block: suspend () -> T): T? = mutex.withLock {
        if (folder in done || !ready()) return@withLock null
        val result = block()
        done += folder
        result
    }
}
