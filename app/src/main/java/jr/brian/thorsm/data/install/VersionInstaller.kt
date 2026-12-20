package jr.brian.thorsm.data.install

import android.content.Context
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.integrity.DownloadCheck
import jr.brian.thorsm.data.integrity.VersionHashes
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.script.ReleasePackage
import jr.brian.thorsm.domain.InstalledVersion
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/** Installs a release package of [folders]' profile into `<install root>/<tag>-<package>/`. One per profile. */
class VersionInstaller(
    private val context: Context,
    private val github: GitHubReleasesClient,
    private val folders: VersionFolders,
    private val hashes: VersionHashes,
    private val io: CoroutineDispatcher,
    /** The script's lock, lifted before a version folder is written; null when the script has none. */
    private val lock: FolderLock? = null,
) {
    /**
     * Downloads [release]'s [pkg] zip and checks it against the SHA-256 GitHub lists for it (refusing it on a mismatch),
     * unpacks its zip root (AYNRAMSCRIPT/) into a fresh folder, points the launchers at that folder's entry script
     * (dropcache_ctl.sh), and swaps it in. A reinstall keeps the profile's user files (dropcache.conf, status, report and
     * apps files). Then it records the SHA-256 of each file it copied, so they can be checked before they run. Returns
     * the folder name. A folder the script has locked is unlocked first; when that fails, so does the install, with
     * [FolderLockedException].
     */
    suspend fun install(release: Release, pkg: ReleasePackage, onProgress: (Long, Long) -> Unit): Result<String> =
        withContext(io) {
            runCatching {
                val profile = folders.profile
                val asset = requireNotNull(release.assets[pkg]) { "release ${release.tag} has no ${pkg.key ?: profile.name} package" }
                // The parser already drops unsafe tags and asset names; checked again because both become paths.
                require(ShellSafe.isSafeName(asset.name)) { "unsafe asset name: ${asset.name}" }
                val name = InstalledVersion.folderName(release.tag, pkg)
                require(ShellSafe.isSafeName(name)) { "unsafe folder name: $name" }
                val root = folders.root.apply { mkdirs() }
                check(root.isDirectory) { "cannot create $root" }
                val zip = File(context.cacheDir, "$DOWNLOAD_DIR/${asset.name}")
                // Staged in app-private storage: shared storage refuses directory renames from apps on the Thor.
                val staging = File(context.cacheDir, "$STAGING_DIR/$name").apply { deleteRecursively() }
                try {
                    github.download(asset.url, zip, onProgress).getOrThrow()
                    val sha256 = asset.sha256
                    if (sha256 != null) {
                        DownloadCheck.verify(zip, sha256, asset.name)
                    } else {
                        AppLog.w(TAG) { "GitHub lists no SHA-256 for ${asset.name} of ${release.tag}; installing it unchecked" }
                    }
                    ZipInstall.extract(zip, staging, profile)
                    ZipInstall.rewriteLaunchers(staging, "${folders.shellPath(name)}/${profile.entry}", profile)
                    // Hashed here, where only ThorSM can write: exactly the files it copies.
                    val installed = hashes.hashesOf(staging)
                    lock?.unlockFor(name)?.getOrThrow()
                    ZipInstall.copyInto(staging, File(root, name), profile)
                    hashes.write(name, installed)
                    AppLog.i(TAG) { "installed $name, ${installed.size} files recorded" }
                    name
                } finally {
                    staging.deleteRecursively()
                    zip.delete()
                }
            }
        }

    private companion object {
        const val TAG = "VersionInstaller"
        const val DOWNLOAD_DIR = "downloads"
        const val STAGING_DIR = "staging"
    }
}

/** The file work of an install, without Android types, so it can be unit tested. The layout is a [ScriptProfile]'s. */
object ZipInstall {
    /** Unpacks the entries under the profile's zip root (`AYNRAMSCRIPT/`) into [target], flattening that folder. */
    fun extract(zip: File, target: File, profile: ScriptProfile = AynRamScriptProfile) {
        target.mkdirs()
        val base = target.toPath().normalize()
        var count = 0
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                if (!name.startsWith(profile.zipRoot)) continue
                val relative = name.removePrefix(profile.zipRoot)
                if (relative.isEmpty()) continue
                val out = File(target, relative)
                // Normalized, not canonical: shared storage is case-insensitive and canonical paths can differ in case.
                val normalized = out.toPath().normalize()
                if (normalized == base || !normalized.startsWith(base)) throw IOException("bad zip entry: $name")
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { input.copyTo(it) }
                    count++
                }
            }
        }
        if (count == 0 || !File(target, profile.entry).isFile) {
            throw IOException("the zip has no ${profile.zipRoot}${profile.entry}")
        }
    }

    /**
     * Copies the unpacked files in [staging] into [target], replacing the release files and keeping the user's files
     * (dropcache.conf, status, report, app list). Release files no longer shipped are removed.
     */
    fun copyInto(staging: File, target: File, profile: ScriptProfile = AynRamScriptProfile) {
        target.mkdirs()
        if (!target.isDirectory) throw IOException("cannot create $target")
        val shipped = staging.listFiles()?.filter { it.isFile }.orEmpty()
        val names = shipped.map { it.name }.toSet()
        target.listFiles()
            ?.filter { it.isFile && it.name !in names && it.name !in profile.userFiles }
            ?.forEach { it.delete() }
        shipped.forEach { it.copyTo(File(target, it.name), overwrite = true) }
    }

    /**
     * Points each of the profile's launchers in [dir] at [ctlPath], and gives the ones a start command runs the
     * profile's `startEnv`. The script's own files are never touched.
     */
    fun rewriteLaunchers(dir: File, ctlPath: String, profile: ScriptProfile = AynRamScriptProfile) {
        val startLaunchers = profile.commands.filter { it.isStart }.flatMap { it.launchers }.toSet()
        profile.launchers.forEach { name ->
            val file = File(dir, name)
            if (!file.isFile) return@forEach
            val env = if (name in startLaunchers) profile.startEnv else emptyList()
            LauncherRewriter.rewrite(file.readText(), ctlPath, profile.entry, env)?.let(file::writeText)
        }
    }
}
