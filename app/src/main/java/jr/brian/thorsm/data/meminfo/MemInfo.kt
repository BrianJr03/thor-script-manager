package jr.brian.thorsm.data.meminfo

/** The /proc/meminfo values the app shows, in kB. */
data class MemInfo(
    val totalKb: Long,
    val freeKb: Long,
    val availableKb: Long,
    val cachedKb: Long,
    val timeMillis: Long,
) {
    companion object {
        private val LINE = Regex("""^(\w+(?:\(\w+\))?):\s+(\d+)\s*kB""")

        fun parse(text: String, timeMillis: Long): MemInfo? {
            val values = text.lineSequence()
                .mapNotNull { LINE.find(it) }
                .associate { it.groupValues[1] to it.groupValues[2].toLong() }
            return MemInfo(
                totalKb = values["MemTotal"] ?: return null,
                freeKb = values["MemFree"] ?: return null,
                availableKb = values["MemAvailable"] ?: 0,
                cachedKb = values["Cached"] ?: 0,
                timeMillis = timeMillis,
            )
        }
    }
}
