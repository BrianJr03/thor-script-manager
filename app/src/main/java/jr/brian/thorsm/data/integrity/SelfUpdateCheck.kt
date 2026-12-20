package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.data.github.AppVersion
import jr.brian.thorsm.data.install.FolderLock
import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.install.ZipInstall
import jr.brian.thorsm.data.script.ReleasePackage
import jr.brian.thorsm.domain.InstalledVersion
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** What became of a version folder whose files changed, checked as an update the script made from its own menu. */
sealed interface SelfUpdateResult {
    /** Every file matched the official release of [to]: recorded as trusted, and the folder now shows as [to]. */
    data class Accepted(val from: String, val to: String) : SelfUpdateResult

    /** Not an official update; [why] is for the log. The folder stays blocked. */
    data class Rejected(val why: String) : SelfUpdateResult

    /** It names a newer release, but GitHub couldn't be reached to check it; [why] is for the log. Still blocked. */
    data class Unreachable(val why: String) : SelfUpdateResult

    /** The update matches, but the script's lock on the folder couldn't be lifted to point its launchers at it. Still blocked. */
    data class Locked(val why: String) : SelfUpdateResult
}

/** How fetching a release's files went. */
sealed interface ReleaseFetch {
    data object Unpacked : ReleaseFetch

    /** GitHub answered, but has no such release or package, or its zip isn't the one it lists ([why]). */
    data class Missing(val why: String) : ReleaseFetch

    /** GitHub couldn't be reached ([why]). */
    data class Unreachable(val why: String) : ReleaseFetch
}

/** Gets a release's files: unpacks the zip of release [tag] for [pkg] into [target], flat, as an install would. */
fun interface ReleaseUnpacker {
    suspend fun unpack(tag: String, pkg: ReleasePackage, target: File): ReleaseFetch
}

/**
 * Checks a version folder whose files changed since ThorSM recorded them, for an update the script made itself from
 * its own menu (the profile's `SelfUpdateSpec`). The folder's file list must name a newer
 * version of the folder's own package; then that release's zip comes from GitHub ([unpacker]) and the folder must hold
 * exactly the files its list names, with those SHA-256s, plus the list itself. Any other file in the folder must be
 * unchanged since the record (a file an older version shipped that the new one doesn't). Only then are the files
 * recorded as trusted, the folder's launchers pointed at it again (the update puts the release's own back), and the
 * folder shown as the new version ([VersionLabels]). It never renames the folder or changes which version is active.
 */
class SelfUpdateCheck(
    private val folders: VersionFolders,
    private val hashes: VersionHashes,
    private val unpacker: ReleaseUnpacker,
    /** Private storage to unpack the release in, where only ThorSM can write. */
    private val stagingDir: File,
    private val io: CoroutineDispatcher,
    /** The script's lock, lifted before the launchers are written; null when the script has none. */
    private val lock: FolderLock? = null,
) {
    private val profile = folders.profile
    private val excluded = FolderHashes.excludedNames(profile)

    suspend fun check(folder: String): SelfUpdateResult = withContext(io) {
        val spec = profile.selfUpdate ?: return@withContext SelfUpdateResult.Rejected("${profile.id} can't update itself")
        if (folder == profile.legacyFolder) return@withContext SelfUpdateResult.Rejected("a manual install isn't checked")
        val recorded = hashes.recorded(folder) ?: return@withContext SelfUpdateResult.Rejected("no record")
        val (installedAs, folderPkg) = InstalledVersion.splitFolderName(folder, profile)
        val pkg = folderPkg ?: return@withContext SelfUpdateResult.Rejected("no package in the folder name")
        val key = pkg.key ?: return@withContext SelfUpdateResult.Rejected("no package in the folder name")
        val current = hashes.label(folder) ?: installedAs
        val dir = folders.folder(folder)
        val listText = readText(File(dir, spec.fileList)) ?: return@withContext SelfUpdateResult.Rejected("no ${spec.fileList}")
        val list = FileList.parse(listText, spec) ?: return@withContext SelfUpdateResult.Rejected("${spec.fileList} can't be read")
        if (list.pkg != key) return@withContext SelfUpdateResult.Rejected("${spec.fileList} is for ${list.pkg}, the folder for $key")
        if (!AppVersion.isNewer(list.version, current)) {
            return@withContext SelfUpdateResult.Rejected("${spec.fileList} names ${list.version}, not newer than $current")
        }
        val listSha256 = runCatching { FolderHashes.sha256(File(dir, spec.fileList)) }.getOrElse {
            return@withContext SelfUpdateResult.Rejected("${spec.fileList} can't be read")
        }
        if (hashes.rejectedList(folder) == listSha256) {
            return@withContext SelfUpdateResult.Rejected("already rejected with this ${spec.fileList}")
        }
        val result = try {
            checkAgainstRelease(folder, dir, pkg, list, recorded, current)
        } catch (e: IOException) {
            return@withContext SelfUpdateResult.Rejected("could not check or record it: ${e.message}")
        }
        // Remembered so the same list isn't fetched again on every command; a new list, a reinstall or Trust clears it.
        if (result is SelfUpdateResult.Rejected) runCatching { hashes.rememberRejected(folder, listSha256) }
        result
    }

    /** The release [list] names, from GitHub, against [dir]'s files. Blocking: called off the main thread. */
    private suspend fun checkAgainstRelease(
        folder: String,
        dir: File,
        pkg: ReleasePackage,
        list: FileList,
        recorded: Map<String, String>,
        current: String,
    ): SelfUpdateResult {
        val spec = requireNotNull(profile.selfUpdate)
        val staging = File(stagingDir, folder)
        staging.deleteRecursively()
        try {
            when (val fetched = unpacker.unpack(list.version, pkg, staging)) {
                is ReleaseFetch.Unreachable -> return SelfUpdateResult.Unreachable(fetched.why)
                is ReleaseFetch.Missing -> return SelfUpdateResult.Rejected(fetched.why)
                ReleaseFetch.Unpacked -> Unit
            }
            val official = readText(File(staging, spec.fileList))?.let { FileList.parse(it, spec) }
            if (official == null || official.pkg != list.pkg || official.version != list.version) {
                return SelfUpdateResult.Rejected("the release's zip has no ${spec.fileList} for ${list.pkg} ${list.version}")
            }
            val expected = official.sums.filterKeys { it.lowercase() !in excluded } +
                (spec.fileList to FolderHashes.sha256(File(staging, spec.fileList)))
            val staged = hashes.hashesOf(staging)
            val unlike = expected.filter { (name, sum) -> staged[name] != sum }.keys
            if (unlike.isNotEmpty()) return SelfUpdateResult.Rejected("the release's zip doesn't match its list: $unlike")
            val now = hashes.hashesOf(dir)
            val problems = mismatches(now, recorded, expected)
            if (problems.isNotEmpty()) return SelfUpdateResult.Rejected("not the release's files: $problems")
            lock?.unlockFor(folder)?.onFailure { return SelfUpdateResult.Locked(it.message.orEmpty()) }
            val trusted = now + pointLaunchers(folder, staging, expected)
            hashes.acceptUpdate(folder, trusted, list.version)
            return SelfUpdateResult.Accepted(current, list.version)
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * Points the release's launchers in [folder] at its own control script again, as an install does, from the staged
     * copies (already checked to be the release's). Returns the new SHA-256 of each one written.
     */
    private fun pointLaunchers(folder: String, staging: File, expected: Map<String, String>): Map<String, String> {
        ZipInstall.rewriteLaunchers(staging, "${folders.shellPath(folder)}/${profile.entry}", profile)
        val dir = folders.folder(folder)
        return profile.launchers.filter { it in expected }.mapNotNull { name ->
            val source = File(staging, name)
            val sum = FolderHashes.sha256(source)
            if (sum == expected[name]) return@mapNotNull null
            source.copyTo(File(dir, name), overwrite = true)
            name to sum
        }.toMap()
    }

    private fun readText(file: File): String? = if (file.isFile) runCatching { file.readText() }.getOrNull() else null

    companion object {
        /**
         * Why the folder's files [now] aren't an update to the release whose files are [expected] (name to SHA-256);
         * empty when they are. A file the release doesn't have must be as [recorded].
         */
        fun mismatches(now: Map<String, String>, recorded: Map<String, String>, expected: Map<String, String>): List<String> {
            val wrong = expected.mapNotNull { (name, sum) ->
                when (now[name]) {
                    sum -> null
                    null -> "missing $name"
                    else -> "changed $name"
                }
            }
            val other = (now.keys - expected.keys).filter { now[it] != recorded[it] }.map { "not in the release: $it" }
            return wrong + other
        }
    }
}
