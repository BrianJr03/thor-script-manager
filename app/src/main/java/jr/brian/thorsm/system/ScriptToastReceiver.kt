package jr.brian.thorsm.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Shows a script's one-line message (SaveScript's save sync status) as a toast. Scripts run as root, where Android
 * refuses their notifications, so they send [ACTION] instead. The manifest guards it with the DUMP permission, so only
 * root and shell can send it.
 */
class ScriptToastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val text = toastText(intent.getStringExtra(EXTRA_TEXT)) ?: return
        // The script's own text, already written for users, so it isn't a ThorSM string resource.
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
    }

    companion object {
        const val ACTION = "jr.brian.thorsm.action.SCRIPT_TOAST"
        const val EXTRA_TEXT = "text"
        const val MAX_LENGTH = 200

        /** The text to show for [raw], trimmed and capped at [MAX_LENGTH] chars, or null when there's nothing to show. */
        fun toastText(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            if (trimmed.length <= MAX_LENGTH) return trimmed
            // Don't cut an emoji or other surrogate pair in half.
            val end = if (trimmed[MAX_LENGTH - 1].isHighSurrogate()) MAX_LENGTH - 1 else MAX_LENGTH
            return trimmed.take(end).trimEnd()
        }
    }
}
