package jr.brian.thorsm.ui.onboarding

/**
 * Whether the tour starts on its own on a first launch (and on the first launch of the version that brings it, for
 * existing users). Off until the real steps land, so a half tour never reaches users; Replay still starts it.
 */
const val TOUR_AUTO_START = false

/**
 * What else is on the top screen that the tour must not cover. The tour starts only once [storageReady] (the storage
 * gate is passed, never on top of it), and hides while the app update dialog or a trust prompt is up, then comes back
 * on the same step.
 */
data class TourGate(
    val storageReady: Boolean = false,
    val updateDialogUp: Boolean = false,
    val trustPromptUp: Boolean = false,
) {
    /** True while the tour has to stay hidden. */
    val blocked: Boolean get() = !storageReady || updateDialogUp || trustPromptUp
}

/** When the tour may start and show. */
object TourArbiter {
    /**
     * Whether to start the tour on its own now: auto-start is on, the tour wasn't [seen] (null: not read yet), it isn't
     * running and hasn't started on its own already, and the storage gate is passed. A dialog that is up doesn't stop
     * it from starting; it only keeps it hidden ([isVisible]).
     */
    fun shouldAutoStart(autoStart: Boolean, seen: Boolean?, running: Boolean, autoStarted: Boolean, gate: TourGate): Boolean =
        autoStart && seen == false && !running && !autoStarted && gate.storageReady

    /** Whether a running tour shows now: never over the storage gate, the update dialog or a trust prompt. */
    fun isVisible(running: Boolean, gate: TourGate): Boolean = running && !gate.blocked
}
