package jr.brian.thorsm.data.integrity

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** A version folder ThorSM didn't install, waiting for the user to trust its files or not. [path] is the folder's. */
data class TrustRequest(val profileId: String, val scriptName: String, val folder: String, val path: String)

enum class TrustAnswer {
    /** Record the files as they are now and run the command. */
    TRUST,

    /** Don't run; the screen opens the script's page in Browse to install a release instead. */
    REINSTALL,

    /** Don't run. */
    CANCEL,
}

/** Asks the user a [TrustRequest] and waits for the answer. */
fun interface TrustAsker {
    suspend fun ask(request: TrustRequest): TrustAnswer
}

/**
 * The trust question the screens show ([request]), one at a time for every script. [ask] waits until a screen calls
 * [answer]; a caller that is cancelled before that takes its question away again.
 */
@Singleton
class TrustPrompts @Inject constructor() : TrustAsker {
    private class Pending(val request: TrustRequest, val answer: CompletableDeferred<TrustAnswer>)

    private val turns = Mutex()
    private val pending = MutableStateFlow<Pending?>(null)

    /** The question to show; null while there is none. */
    val request: Flow<TrustRequest?> = pending.map { it?.request }

    override suspend fun ask(request: TrustRequest): TrustAnswer = turns.withLock {
        val waiting = Pending(request, CompletableDeferred())
        pending.value = waiting
        try {
            waiting.answer.await()
        } finally {
            pending.compareAndSet(waiting, null)
        }
    }

    /** Answers [request], when it is still the question shown. */
    fun answer(request: TrustRequest, answer: TrustAnswer) {
        pending.value?.takeIf { it.request == request }?.answer?.complete(answer)
    }
}
