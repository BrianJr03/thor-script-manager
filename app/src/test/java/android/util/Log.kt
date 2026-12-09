package android.util

/**
 * Stands in for Android's log in unit tests, where the SDK's own is a stub that throws, so code that logs through the
 * app's log facade (AppLog) can be tested. It drops every message. Test classes come before the SDK on the unit test
 * classpath, so this one is used there, and only there.
 */
@Suppress("unused", "FunctionOnlyReturningConstant")
object Log {
    @JvmStatic
    fun d(tag: String?, msg: String?): Int = 0

    @JvmStatic
    fun i(tag: String?, msg: String?): Int = 0

    @JvmStatic
    fun w(tag: String?, msg: String?, tr: Throwable?): Int = 0

    @JvmStatic
    fun e(tag: String?, msg: String?, tr: Throwable?): Int = 0
}
