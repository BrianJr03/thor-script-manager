package jr.brian.thorsm.data.integrity

import jr.brian.thorsm.core.ShellSafe
import jr.brian.thorsm.data.profile.SelfUpdateSpec

/** A release's file list (AynRamScript's dropcache_files.txt): its package, its version and each file's SHA-256. */
data class FileList(val pkg: String, val version: String, val sums: Map<String, String>) {
    companion object {
        private const val SEPARATOR = "  "
        private const val COMMENT = "#"
        private const val VALUE_GROUP = "\\E([A-Za-z0-9._-]+)\\Q"
        private val SHA_256_HEX = Regex("[0-9a-f]{64}")

        /**
         * [text] read as [spec]'s file list: the header line with the package and version, then `<sha256>  <name>` lines
         * (blank and `#` lines skipped). Null when the header isn't [spec]'s or a line isn't one of those, so a list that
         * can't be read never counts as an official one.
         */
        fun parse(text: String, spec: SelfUpdateSpec): FileList? {
            val lines = text.replace("\r\n", "\n").lines()
            val (pkg, version) = header(lines.firstOrNull().orEmpty(), spec.header) ?: return null
            if (!ShellSafe.isSafeName(pkg) || !ShellSafe.isSafeName(version)) return null
            val sums = sortedMapOf<String, String>()
            lines.drop(1).filter { it.isNotBlank() && !it.startsWith(COMMENT) }.forEach { line ->
                val sum = line.substringBefore(SEPARATOR)
                val name = line.substringAfter(SEPARATOR, missingDelimiterValue = "")
                if (!SHA_256_HEX.matches(sum) || !ShellSafe.isSafeName(name) || name in sums) return null
                sums[name] = sum
            }
            return FileList(pkg, version, sums)
        }

        /**
         * The package and version in [line], matched against [template] with each placeholder standing for one safe
         * name and everything else literal; null when it doesn't match or the template lacks either placeholder.
         */
        private fun header(line: String, template: String): Pair<String, String>? {
            val pkgAt = template.indexOf(SelfUpdateSpec.PACKAGE_PLACEHOLDER)
            val versionAt = template.indexOf(SelfUpdateSpec.VERSION_PLACEHOLDER)
            if (pkgAt < 0 || versionAt < 0) return null
            val pattern = Regex.escape(template)
                .replace(SelfUpdateSpec.PACKAGE_PLACEHOLDER, VALUE_GROUP)
                .replace(SelfUpdateSpec.VERSION_PLACEHOLDER, VALUE_GROUP)
            val values = Regex(pattern).matchEntire(line)?.groupValues ?: return null
            return if (pkgAt < versionAt) values[1] to values[2] else values[2] to values[1]
        }
    }
}
