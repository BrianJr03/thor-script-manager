package jr.brian.thorsm.ui.top

/**
 * Where the top screen was when the onboarding tour started: the [section] shown, and whether focus was in its content
 * pane ([inPane]) or on the rail. [left] is set once a step showed another section, even if a later step came back
 * here. The screen comes back here when the tour ends.
 */
data class TourReturnPoint(val section: TopSection, val inPane: Boolean, val left: Boolean = false) {
    /**
     * Whether focus has to be put back once the tour ends: a step showed another section ([shown], or [left] and came
     * back, which took the focused control away and let Android hand focus to the first control on screen), or the
     * screen lost focus to the tour layer ([screenHasFocus] false). Otherwise the tour only swallowed keys and focus
     * never moved.
     */
    fun needsRestore(shown: TopSection, screenHasFocus: Boolean): Boolean = left || shown != section || !screenHasFocus
}
