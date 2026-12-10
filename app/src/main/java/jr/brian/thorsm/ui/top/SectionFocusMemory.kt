package jr.brian.thorsm.ui.top

/**
 * The control last used in each section, so going back to a section (Right or A on the rail, L1/R1) lands where you
 * left it. [show] names the section on screen; [focused] records a control taking focus in it. A section never
 * entered keeps what it had before.
 */
class SectionFocusMemory<S : Any, K : Any> {
    private val saved = HashMap<S, K>()
    /** The section on screen, the one [focused] records into. */
    var shown: S? = null
        private set

    fun show(section: S) {
        shown = section
    }

    fun focused(key: K) {
        shown?.let { saved[it] = key }
    }

    /** The control last used in [section]; null when none was, so focus goes to its first control. */
    fun recall(section: S): K? = saved[section]

    /** Forgets every section, for when their controls change (another script's sections). */
    fun forget() {
        saved.clear()
    }
}
