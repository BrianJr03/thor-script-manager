package jr.brian.thorsm.data.install

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.di.IoDispatcher
import jr.brian.thorsm.domain.InstalledVersion
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Installs a release package into `<install root>/<tag>-<package>/`. */
@Singleton
class VersionInstaller @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val github: GitHubReleasesClient,
    private val folders: VersionFolders,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    /**
     * Downloads [release]'s [pkg] zip, unpacks its AYNRAMSCRIPT/ contents into a fresh folder, points the launchers at
     * that folder's dropcache_ctl.sh, and swaps it in. A reinstall keeps the folder's dropcache.conf, status, report and
     * apps files. Returns the folder name.
     */
    suspend fun install(release: Release, pkg: ScriptPackage, onProgress: (Long, Long) -> Unit): Result<String> =
        withContext(io) {
            runCatching {
                val asset = requireNotNull(release.assets[pkg]) { "release ${release.tag} has no ${pkg.key} package" }
                // The parser already drops unsafe tags and asset names; checked again because both become paths.
                require(ShellSafe.isSafeName(asset.name)) { "unsafe asset name: ${asset.name}" }
                val name = InstalledVersion.folderName(release.tag, pkg)
                require(ShellSafe.isSafeName(name)) { "unsafe folder name: $name" }
                val root = folders.root.apply { mkdirs() }
                check(root.isDirectory) { "cannot create $root" }
                val zip = File(context.cacheDir, "$DOWNLOAD_DIR/${asset.name}")
                github.download(asset.url, zip, onProgress).getOrThrow()
                // Staged in app-private storage: shared storage refuses directory renames from apps on the Thor.
                val staging = File(context.cacheDir, "$STAGING_DIR/$name").apply { deleteRecursively() }
                try {
                    ZipInstall.extract(zip, staging)
                    ZipInstall.rewriteLaunchers(staging, "${folders.shellPath(name)}/${folders.profile.entry}")
                    ZipInstall.copyInto(staging, File(root, name))
                    AppLog.i(TAG) { "installed $name" }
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

    /** Points each of the profile's launchers in [dir] at [ctlPath]. The script's own files are never touched. */
    fun rewriteLaunchers(dir: File, ctlPath: String, profile: ScriptProfile = AynRamScriptProfile) {
        profile.launchers.forEach { name ->
            val file = File(dir, name)
            if (!file.isFile) return@forEach
            LauncherRewriter.rewrite(file.readText(), ctlPath, profile.entry)?.let(file::writeText)
        }
    }
}
