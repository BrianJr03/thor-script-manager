package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.data.install.VersionFolders
import jr.brian.thorsm.data.profile.ScriptProfile
import java.io.File
import java.security.MessageDigest

/** A version folder's files now, next to what ThorSM recorded for them. */
sealed interface FolderCheck {
    /** Every recorded file is there and unchanged, and no other file is. */
    data object Match : FolderCheck

    /** ThorSM has no record of the folder: copied there by hand, or installed before ThorSM recorded its installs. */
    data object Unrecorded : FolderCheck

    /** Files whose content [changed], files [added] and files [missing] since the record. */
    data class Changed(val changed: Set<String>, val added: Set<String>, val missing: Set<String>) : FolderCheck
}

/**
 * The SHA-256 of each file a version runs from, and how they compare with a record. Only the files right in the folder
 * count: installs copy files only, and a manual install's folder holds the version folders. The files the script and
 * the user change are left out ([excludedNames]). No Android types, so it can be unit tested.
 */
object FolderHashes {
    private const val SHA_256 = "SHA-256"
    private const val BUFFER_SIZE = 64 * 1024
    private const val RECORD_SEPARATOR = "  "
    private val SHA_256_HEX = Regex("[0-9a-f]{64}")

    /**
     * The file names left out, lowercase since shared storage ignores case: the profile's user files and the files it
     * writes, its status, settings, report and apps list files, each command's output file, and ThorSM's own temporary
     * copy of each while it rewrites one.
     */
    fun excludedNames(profile: ScriptProfile): Set<String> {
        val declared = listOfNotNull(profile.status.file, profile.config?.file, profile.reportFile, profile.appsListFile)
        val names = profile.userFiles + profile.writtenFiles + declared + profile.commands.mapNotNull { it.outputFile }
        return (names + names.map(VersionFolders::tempName)).mapTo(sortedSetOf()) { it.lowercase() }
    }

    /** The lowercase hex SHA-256 of each file right in [dir] whose name isn't in [excluded], by name. */
    fun of(dir: File, excluded: Set<String>): Map<String, String> =
        dir.listFiles().orEmpty()
            .filter { it.isFile && it.name.lowercase() !in excluded }
            .associateTo(sortedMapOf()) { it.name to sha256(it) }

    /** [file]'s SHA-256 as lowercase hex. */
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance(SHA_256)
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** [now] against [recorded]; [FolderCheck.Unrecorded] when there is no record. */
    fun compare(recorded: Map<String, String>?, now: Map<String, String>): FolderCheck {
        if (recorded == null) return FolderCheck.Unrecorded
        val changed = recorded.filter { (name, hash) -> name in now && now[name] != hash }.keys
        val added = now.keys - recorded.keys
        val missing = recorded.keys - now.keys
        return if (changed.isEmpty() && added.isEmpty() && missing.isEmpty()) {
            FolderCheck.Match
        } else {
            FolderCheck.Changed(changed, added, missing)
        }
    }

    /** [hashes] as `sha256sum` lines (`<hex>  <name>`), sorted by name. */
    fun encode(hashes: Map<String, String>): String =
        hashes.toSortedMap().entries.joinToString("") { (name, hash) -> "$hash$RECORD_SEPARATOR$name\n" }

    /** [encode]'s text read back; null when a line isn't one it writes. */
    fun decode(text: String): Map<String, String>? {
        val hashes = sortedMapOf<String, String>()
        text.lineSequence().filter { it.isNotEmpty() }.forEach { line ->
            val hash = line.substringBefore(RECORD_SEPARATOR)
            val name = line.substringAfter(RECORD_SEPARATOR, missingDelimiterValue = "")
            if (!SHA_256_HEX.matches(hash) || name.isEmpty()) return null
            hashes[name] = hash
        }
        return hashes
    }
}
