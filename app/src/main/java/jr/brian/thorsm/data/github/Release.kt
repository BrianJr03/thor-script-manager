package jr.brian.thorsm.data.github

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.script.ReleasePackage
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.data.script.SinglePackage
import jr.brian.thorsm.data.script.releasePackage
import org.json.JSONArray
import java.time.Instant

/** A GitHub release of a script and the zip for each package it ships. */
data class Release(
    val tag: String,
    val name: String,
    val publishedAt: Instant?,
    val notes: String,
    val prerelease: Boolean,
    val assets: Map<ReleasePackage, ReleaseAsset>,
)

data class ReleaseAsset(val name: String, val url: String, val sizeBytes: Long)

/** Parses the `GET /repos/{owner}/{repo}/releases` response. */
object ReleaseJsonParser {
    /**
     * Tags and asset names become folder and file names and reach root shell commands, so a release whose tag fails
     * [ShellSafe.isSafeName] is left out, as is an asset whose name fails it. [onSkip] hears why. Only [profile]'s
     * packages are kept (see [packageOf]).
     */
    fun parse(json: String, profile: ScriptProfile = AynRamScriptProfile, onSkip: (String) -> Unit = {}): List<Release> {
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
                val pkg = packageOf(name, profile) ?: return@mapNotNull null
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

    /**
     * The package an asset is. With variants, `AynRamScript-16gb.zip` and 8.0's `AynRamScript-8.0-16gb.zip` both map to
     * [ScriptPackage.GB16] ([ScriptProfile.variantKeyOf]). Without variants the asset pattern is the exact asset name
     * (`SaveScript.zip`), which maps to [SinglePackage].
     */
    fun packageOf(assetName: String, profile: ScriptProfile = AynRamScriptProfile): ReleasePackage? =
        if (profile.variants.isEmpty()) {
            SinglePackage.takeIf { assetName == profile.assetPattern }
        } else {
            profile.variantKeyOf(assetName)?.let(profile::releasePackage)
        }
}
