package jr.brian.thorsm.ui.performance

/**
 * Test tags for the Performance controls and cards, `section.kind.id` (see FocusOrderTestKit in the unit tests). The
 * focus-order tests and adb/uiautomator runs (tags are resource ids there) find controls by these, so keep them stable.
 */
object PerformanceTags {
    private const val PREFIX = "performance"
    private const val CARD = "$PREFIX.card"

    const val RELOAD = "$PREFIX.button.reload"
    const val LIVE_MEMORY = "$CARD.live_memory"
    const val SUMMARY = "$CARD.summary"
    const val CHART_FREE = "$CARD.chart_free"
    const val CHART_CACHE = "$CARD.chart_cache"
    const val CHART_PSI = "$CARD.chart_psi"
    const val CHART_NORMAL_FREE = "$CARD.chart_normal_free"
    const val APPS = "$CARD.apps"
    const val USAGE = "$CARD.usage"
    const val CHART_CPU = "$CARD.chart_cpu"
    const val CHART_MEMORY = "$CARD.chart_memory"
    const val STORAGE = "$CARD.storage"
    const val SNAPSHOT_SIZE = "$CARD.snapshot_size"

    /** A session chip, by its place in the list. */
    fun session(index: Int): String = "$PREFIX.chip.session_$index"

    /** A timeline card, by its place on screen (newest first). */
    fun timeline(index: Int): String = "$CARD.timeline_$index"
}
