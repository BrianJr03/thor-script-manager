package jr.brian.thorsm.core

import android.util.Log

/** The app's log facade. Messages are lambdas, so they're only built when logged. */
object AppLog {
    private const val PREFIX = "ThorSM/"

    fun d(tag: String, message: () -> String) {
        Log.d(PREFIX + tag, message())
    }

    fun i(tag: String, message: () -> String) {
        Log.i(PREFIX + tag, message())
    }

    fun w(tag: String, throwable: Throwable? = null, message: () -> String) {
        Log.w(PREFIX + tag, message(), throwable)
    }

    fun e(tag: String, throwable: Throwable? = null, message: () -> String) {
        Log.e(PREFIX + tag, message(), throwable)
    }
}
