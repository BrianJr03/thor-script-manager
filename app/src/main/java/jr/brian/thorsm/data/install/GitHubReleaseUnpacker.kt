package jr.brian.thorsm.data.install

import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.integrity.DownloadCheck
import jr.brian.thorsm.data.integrity.DownloadMismatchException
import jr.brian.thorsm.data.integrity.ReleaseFetch
import jr.brian.thorsm.data.integrity.ReleaseUnpacker
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.script.ReleasePackage
import java.io.File
import java.io.IOException

/**
 * A release's files from GitHub, the way an install gets them: the release zip for the package, checked against the
 * SHA-256 GitHub lists for it and unpacked flat ([ZipInstall.extract]). [cacheDir] is the app's private cache.
 */
class GitHubReleaseUnpacker(
    private val github: GitHubReleasesClient,
    private val profile: ScriptProfile,
    private val cacheDir: File,
) : ReleaseUnpacker {
    override suspend fun unpack(tag: String, pkg: ReleasePackage, target: File): ReleaseFetch {
        val releases = github.releases(profile).getOrElse { return ReleaseFetch.Unreachable("releases: ${it.message}") }
        val release = releases.firstOrNull { it.tag == tag || it.tag == "$TAG_PREFIX$tag" }
            ?: return ReleaseFetch.Missing("GitHub has no release $tag")
        val asset = release.assets[pkg] ?: return ReleaseFetch.Missing("release $tag has no ${pkg.key} package")
        val zip = File(cacheDir, "$DOWNLOAD_DIR/${asset.name}")
        return try {
            github.download(asset.url, zip) { _, _ -> }.getOrElse { return ReleaseFetch.Unreachable("download: ${it.message}") }
            val sha256 = asset.sha256
            if (sha256 != null) {
                DownloadCheck.verify(zip, sha256, asset.name)
            } else {
                AppLog.w(TAG) { "GitHub lists no SHA-256 for ${asset.name} of $tag; checking its files by its own list only" }
            }
            ZipInstall.extract(zip, target, profile)
            ReleaseFetch.Unpacked
        } catch (e: DownloadMismatchException) {
            ReleaseFetch.Missing(e.message.orEmpty())
        } catch (e: IOException) {
            ReleaseFetch.Missing("could not unpack ${asset.name}: ${e.message}")
        } finally {
            zip.delete()
        }
    }

    private companion object {
        const val TAG = "ReleaseUnpacker"
        const val TAG_PREFIX = "v"
        const val DOWNLOAD_DIR = "self_update"
    }
}
