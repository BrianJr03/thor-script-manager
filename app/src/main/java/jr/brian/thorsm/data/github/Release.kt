package jr.brian.thorsm.data.github

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.script.ScriptPackage
import org.json.JSONArray
import java.time.Instant

/** A GitHub release of AynRamScript and the zip for each package it ships. */
data class Release(
    val tag: String,
    val name: String,
    val publishedAt: Instant?,
    val notes: String,
    val prerelease: Boolean,
    val assets: Map<ScriptPackage, ReleaseAsset>,
)

data class ReleaseAsset(val name: String, val url: String, val sizeBytes: Long)

/** Parses the `GET /repos/{owner}/{repo}/releases` response. */
object ReleaseJsonParser {
    private const val ASSET_EXTENSION = ".zip"

    /**
     * Tags and asset names become folder and file names and reach root shell commands, so a release whose tag fails
     * [ShellSafe.isSafeName] is left out, as is an asset whose name fails it. [onSkip] hears why.
     */
    fun parse(json: String, onSkip: (String) -> Unit = {}): List<Release> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            if (o.optBoolean("draft")) return@mapNotNull null
            val tag = o.optString("tag_name").ifEmpty { return@mapNotNull null }
            if (!ShellSafe.isSafeName(tag)) {
                onSkip("release tag $tag")
                return@mapNotNull null
            }
            val assetsJson = o.optJSONArray("assets") ?: JSONArray()
            val assets = (0 until assetsJson.length()).mapNotNull { j ->
                val a = assetsJson.optJSONObject(j) ?: return@mapNotNull null
                val name = a.optString("name")
                val pkg = packageOf(name) ?: return@mapNotNull null
                if (!ShellSafe.isSafeName(name)) {
                    onSkip("asset $name in $tag")
                    return@mapNotNull null
                }
                pkg to ReleaseAsset(name, a.optString("browser_download_url"), a.optLong("size"))
            }.toMap()
            Release(
                tag = tag,
                name = o.optString("name").ifEmpty { tag },
                publishedAt = runCatching { Instant.parse(o.optString("published_at")) }.getOrNull(),
                notes = o.optString("body").replace("\r\n", "\n").trim(),
                prerelease = o.optBoolean("prerelease"),
                assets = assets,
            )
        }
    }

    /** `AynRamScript-16gb.zip` and 8.0's `AynRamScript-8.0-16gb.zip` both map to [ScriptPackage.GB16]. */
    fun packageOf(assetName: String): ScriptPackage? {
        if (!assetName.endsWith(ASSET_EXTENSION)) return null
        val key = assetName.removeSuffix(ASSET_EXTENSION).substringAfterLast('-')
        return ScriptPackage.fromKey(key)
    }
}
