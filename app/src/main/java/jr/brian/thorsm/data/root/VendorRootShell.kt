package jr.brian.thorsm.data.root

import android.os.IBinder
import android.os.Parcel
import jr.brian.thorsm.core.AppLog
import java.nio.charset.StandardCharsets

/**
 * Client for the AYN Thor firmware's `PServerBinder` service, which runs a shell command as root for the caller.
 * Ported from Command Panel.
 *
 * Protocol is the vendor's own (the stock `com.odin.dualscreen.assistant` uses the same binder): service name
 * `PServerBinder`, transaction `0`, request is a two-element string array `[command, waitFlag]` where waitFlag is
 * "1" to wait for and return stdout, the reply is a UTF-8 byte array. No interface token.
 *
 * Other handhelds (e.g. Retroid) don't have it; [isAvailable] is false there and the app falls back to the firmware's
 * Run script as Root menu.
 */
object VendorRootShell {
    private const val TAG = "VendorRootShell"
    private const val SERVICE = "PServerBinder"
    private const val SERVICE_MANAGER = "android.os.ServiceManager"
    private const val GET_SERVICE = "getService"

    @Volatile
    private var cached: IBinder? = null

    /** Why the last lookup found no root shell, for Settings; null once it's found. */
    @Volatile
    var lastError: String? = null
        private set

    private fun binder(): IBinder? {
        cached?.let { if (it.isBinderAlive) return it }
        return try {
            val sm = Class.forName(SERVICE_MANAGER)
            val get = sm.getMethod(GET_SERVICE, String::class.java)
            (get.invoke(null, SERVICE) as? IBinder).also {
                cached = it
                lastError = if (it == null) "$SERVICE not found in ServiceManager" else null
            }
        } catch (t: Throwable) {
            AppLog.w(TAG, t) { "ServiceManager.getService($SERVICE) failed" }
            lastError = "ServiceManager.getService($SERVICE): ${t.javaClass.simpleName}: ${t.message}"
            null
        }
    }

    fun isAvailable(): Boolean = binder() != null

    /** Runs [command] as root. Returns stdout (trimmed) when [wait], "" on an empty reply, or null if unreachable. */
    fun exec(command: String, wait: Boolean = true): String? {
        val b = binder() ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeStringArray(arrayOf(command, if (wait) "1" else "0"))
            b.transact(0, data, reply, 0)
            val bytes = reply.createByteArray()
            if (bytes != null) String(bytes, StandardCharsets.UTF_8).trimEnd() else ""
        } catch (t: Throwable) {
            AppLog.w(TAG, t) { "exec failed: $command" }
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
