package jr.brian.thorsm.data.github

import jr.brian.thorsm.core.ShellSafe
import org.json.JSONObject

/** A release of ThorSM itself, with its APK. */
data class AppRelease(
    val tag: String,
    /** The tag without a leading v: 1.1.0. */
    val version: String,
    val notes: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
)

/** Parses `GET /repos/{owner}/{repo}/releases/latest` for ThorSM. */
object AppReleaseParser {
    private const val APK_EXTENSION = ".apk"

    fun parse(json: String): AppRelease {
        val o = JSONObject(json)
        val tag = o.getString("tag_name")
        val assets = o.optJSONArray("assets")
        val apk = (0 until (assets?.length() ?: 0))
            .mapNotNull { assets?.optJSONObject(it) }
            // The name becomes a file name in the cache and part of the root `pm install` command.
            .firstOrNull { it.optString("name").let { name -> name.endsWith(APK_EXTENSION) && ShellSafe.isSafeName(name) } }
            ?: error("release $tag has no APK")
        return AppRelease(
            tag = tag,
            version = tag.removePrefix("v").removePrefix("V"),
            notes = o.optString("body").replace("\r\n", "\n").trim(),
            apkName = apk.getString("name"),
            apkUrl = apk.getString("browser_download_url"),
            apkSize = apk.optLong("size"),
        )
    }
}

/** Compares dotted versions (1.10.0 > 1.9.2). Anything after a - (such as -debug) is ignored. */
object AppVersion {
    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0

    fun compare(a: String, b: String): Int {
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val diff = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    private fun parts(version: String): List<Int> =
        version.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
}
