package jr.brian.thorsm.ui.onboarding

import androidx.annotation.StringRes
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.top.TopSection

/**
 * A region of the top screen the tour can spotlight. A composable marks itself as one with [tourTarget]. [inPane]
 * regions live in the scrolling content pane and are clipped to it (see [tourPane]); the rest (the rail) are not.
 */
enum class TourSpot(val inPane: Boolean) {
    /** The section rail, switcher included. */
    RAIL(inPane = false),

    /** The script switcher pill at the top of the rail (only with more than one script). */
    SWITCHER(inPane = false),

    /** The control panel beside the content (single-screen devices only; on the Thor it is on the bottom screen). */
    PANEL(inPane = false),

    /** The Tools section's header and tool cards. */
    TOOLS(inPane = true),

    /** The Report card in Tools, for a script that asks for device reports. */
    REPORT(inPane = true),

    /** The Replay tour card in Settings. */
    REPLAY_TOUR(inPane = true),
}

/** One line of a step's controls legend: a gamepad glyph ("A", "L1/R1") and what it does. */
data class TourControl(@param:StringRes val glyphRes: Int, @param:StringRes val labelRes: Int)

/**
 * One stop on the tour: the [section] to show (null keeps the current one) and the [spot] to light (null: none, a
 * centered callout). A spot that isn't on screen (its section is hidden for this script, the rail is in full screen,
 * a card that needs a script) falls back to the centered callout too. [controls] lists buttons to teach, shown under
 * the body. A [deviceReportOnly] step shows only for a script that asks for device reports ([tourSteps]).
 */
data class TourStep(
    val section: TopSection?,
    val spot: TourSpot?,
    @param:StringRes val titleRes: Int,
    @param:StringRes val bodyRes: Int,
    val controls: List<TourControl> = emptyList(),
    val deviceReportOnly: Boolean = false,
)

/**
 * The tour's steps: a centered welcome, the rail, the switcher, the control panel (explained in words on the Thor, where
 * it is on the bottom screen), Tools, the device report (only for a script that asks for one, see [tourSteps]), and
 * Settings, where the tour can be replayed.
 */
val TOUR_STEPS: List<TourStep> = listOf(
    TourStep(null, null, R.string.tour_welcome_title, R.string.tour_welcome_body),
    TourStep(
        null, TourSpot.RAIL, R.string.tour_rail_title, R.string.tour_rail_body,
        controls = listOf(
            TourControl(R.string.glyph_shoulders, R.string.tour_rail_control_sections),
            TourControl(R.string.glyph_y, R.string.hint_fullscreen),
        ),
    ),
    TourStep(
        null, TourSpot.SWITCHER, R.string.tour_switcher_title, R.string.tour_switcher_body,
        controls = listOf(TourControl(R.string.glyph_triggers, R.string.tour_switcher_control_scripts)),
    ),
    TourStep(null, TourSpot.PANEL, R.string.tour_panel_title, R.string.tour_panel_body),
    TourStep(TopSection.TOOLS, TourSpot.TOOLS, R.string.tour_tools_title, R.string.tour_tools_body),
    TourStep(
        TopSection.TOOLS, TourSpot.REPORT, R.string.tour_device_report_title, R.string.tour_device_report_body,
        deviceReportOnly = true,
    ),
    TourStep(TopSection.SETTINGS, TourSpot.REPLAY_TOUR, R.string.tour_settings_title, R.string.tour_settings_body),
)

/** The tour for the active script: [TOUR_STEPS] without the device report step unless the script asks for reports. */
fun tourSteps(deviceReport: Boolean): List<TourStep> = TOUR_STEPS.filter { deviceReport || !it.deviceReportOnly }

/** The step after [step] in a tour of [count] steps, or null when the tour ends there. */
fun tourNextStep(step: Int, count: Int): Int? = (step + 1).takeIf { it < count }

/** The step before [step], or null when Back leaves the tour (on its first step). */
fun tourBackStep(step: Int): Int? = (step - 1).takeIf { it >= 0 }
