package jr.brian.thorsm.core

/** Paths on the internal shared storage, which a root shell may name as `/sdcard/`, `/storage/emulated/0/` or `/data/media/0/`. */
object StoragePaths {
    private const val SDCARD = "/sdcard/"
    private const val SEPARATOR = '/'
    private val ALIASES = listOf("/storage/emulated/0/", "/data/media/0/")

    /** [path] under `/sdcard/` when it is on the internal storage, trimmed and without a trailing `/`. */
    fun normalize(path: String): String {
        val trimmed = path.trim().trimEnd(SEPARATOR)
        val alias = ALIASES.firstOrNull { trimmed.startsWith(it) } ?: return trimmed
        return SDCARD + trimmed.removePrefix(alias)
    }

    /** Shared storage ignores case, so Download/AYNRAMSCRIPT and Download/AynRamScript are one folder. */
    fun sameFolder(a: String, b: String): Boolean = normalize(a).equals(normalize(b), ignoreCase = true)
}
