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

/** A release's zip. [sha256] is the lowercase hex SHA-256 GitHub lists for it, or null when it lists none. */
data class ReleaseAsset(val name: String, val url: String, val sizeBytes: Long, val sha256: String? = null)

/** Parses the `GET /repos/{owner}/{repo}/releases` response. */
object ReleaseJsonParser {
    private const val KEY_DIGEST = "digest"
    private const val SHA_256_PREFIX = "sha256:"
    private val SHA_256_HEX = Regex("[0-9a-f]{64}")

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
                val digest = if (a.isNull(KEY_DIGEST)) null else a.optString(KEY_DIGEST)
                pkg to ReleaseAsset(name, a.optString("browser_download_url"), a.optLong("size"), sha256Of(digest))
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
     * The SHA-256 in an asset's `digest` (`sha256:<64 hex digits>`), as lowercase hex; null when there is none or it is
     * another kind of digest.
     */
    fun sha256Of(digest: String?): String? {
        val value = digest?.trim() ?: return null
        if (!value.startsWith(SHA_256_PREFIX, ignoreCase = true)) return null
        return value.substring(SHA_256_PREFIX.length).lowercase().takeIf(SHA_256_HEX::matches)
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
