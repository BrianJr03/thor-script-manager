package jr.brian.thorsm.ui.top

/**
 * A place in the top screen to open from outside (a notification, a link from another section): [section], and for
 * Browse the script whose page to show. Opening it never changes the active script.
 */
data class SectionRequest(val section: TopSection, val browseProfileId: String? = null) {
    companion object {
        /** What release alerts from 1.3.0 and earlier name; Browse replaced it. */
        private const val LEGACY_VERSIONS = "VERSIONS"

        /**
         * The request an intent's extras name: [sectionName] is a [TopSection] name, and [profileId] the script whose
         * Browse page to open (ignored for other sections). Null when no section is named.
         */
        fun of(sectionName: String?, profileId: String?): SectionRequest? {
            val section = when (sectionName) {
                null -> return null
                LEGACY_VERSIONS -> TopSection.BROWSE
                else -> TopSection.entries.firstOrNull { it.name == sectionName } ?: return null
            }
            return SectionRequest(section, profileId.takeIf { section == TopSection.BROWSE })
        }
    }
}
