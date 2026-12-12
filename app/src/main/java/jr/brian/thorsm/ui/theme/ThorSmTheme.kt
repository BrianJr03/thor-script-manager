package jr.brian.thorsm.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class ThorSmSpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    /** Width of the top screen's section rail. */
    val railWidth: Dp = 220.dp,
    /** Width of the control panel when it shares the top screen. */
    val sidePanelWidth: Dp = 340.dp,
    /** Minimum touch target. */
    val touchTarget: Dp = 48.dp,
    /** Height of the big control panel buttons. */
    val bigButton: Dp = 72.dp,
    /** Max width of the bottom panel's memory graph and of its buttons under it. */
    val panelGraphMaxWidth: Dp = 520.dp,
    val focusRing: Dp = 2.dp,
    /** Band in [ThorSmColors.focusGap] just inside a focus ring, so the ring stands apart from any fill. */
    val focusGap: Dp = 2.dp,
    val border: Dp = 1.dp,
    val chartHeight: Dp = 140.dp,
    val sparklineHeight: Dp = 56.dp,
    val chartStroke: Dp = 2.dp,
    val markerStroke: Dp = 1.dp,
    /** Thickness of a size bar (Performance's backup storage). */
    val sizeBar: Dp = 8.dp,
    val dialogWidth: Dp = 520.dp,
    /** A dialog with two panes side by side (a list and its details, e.g. the snapshot browser), or long text. */
    val dialogWidthWide: Dp = 880.dp,
    /** Max height of a picker dialog's list or a dialog's long text (release notes), so its buttons stay on screen. */
    val pickerDialogMaxHeight: Dp = 420.dp,
    /** A row in a picker or browser list: one title line and one caption line, above the touch target. */
    val listRowHeight: Dp = 56.dp,
    /** Height of the script switcher at the top of the section rail. */
    val railSwitcherHeight: Dp = 64.dp,
    /** Margin kept between a focused control and the edge of a scrolling pane. */
    val focusScrollMargin: Dp = 24.dp,
    val appIcon: Dp = 40.dp,
    val none: Dp = 0.dp,
    /** A line in the Code viewer: dense enough to read a script, still tappable. */
    val codeRow: Dp = 30.dp,
    /** Max height of the line explanation under the code list on a single screen. */
    val explanationHeight: Dp = 260.dp,
    val explanationWidth: Dp = 1200.dp,
    /** Width of the scrollbar beside long text. */
    val scrollbar: Dp = 4.dp,
    /** The narrowest a search field beside other controls gets before it moves to a line of its own. */
    val searchFieldMin: Dp = 160.dp,
    /** A list header narrower than this puts its controls on lines of their own instead of two compact rows. */
    val compactHeaderMinWidth: Dp = 520.dp,
    /** Room between the tour's spotlight cutout and the control it lights. */
    val spotlightPadding: Dp = 8.dp,
    /** Width of the tour's pulsing halo around the cutout. */
    val spotlightHalo: Dp = 3.dp,
    /** How far the halo grows out from the cutout at the top of a pulse. */
    val spotlightHaloReach: Dp = 8.dp,
    /** The shortest a cutout gets when a tall target is cut short to leave room for the callout. */
    val spotlightMinHeight: Dp = 56.dp,
    /** Width of the tour's callout card. */
    val tourCalloutWidth: Dp = 420.dp,
    /** Gap between the spotlight cutout and the callout. */
    val tourCalloutGap: Dp = 16.dp,
    /** The least room kept between the callout and the screen's edges. */
    val tourCalloutMargin: Dp = 16.dp,
    /** A step dot in the tour's callout. */
    val tourStepDot: Dp = 8.dp,
)

@Immutable
data class ThorSmShapes(
    val card: RoundedCornerShape = RoundedCornerShape(18.dp),
    val control: RoundedCornerShape = RoundedCornerShape(12.dp),
    val pill: RoundedCornerShape = RoundedCornerShape(50),
    val dialog: RoundedCornerShape = RoundedCornerShape(22.dp),
)

@Immutable
data class ThorSmType(
    val display: TextStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    val title: TextStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
    val subtitle: TextStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    val body: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    val label: TextStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    val caption: TextStyle = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    val mono: TextStyle = TextStyle(fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp),
    val button: TextStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    val bigButton: TextStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp),
    val metric: TextStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp),
)

/**
 * Motion tokens. With reduced motion (animator duration scale 0, read live by [rememberReducedMotion]) every spec
 * snaps, springs don't bounce and the tour's pulse stops.
 */
@Immutable
data class ThorSmMotion(val reduced: Boolean = false) {
    fun <T> quick(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(QUICK_MS)
    fun <T> standard(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(STANDARD_MS)

    /** The tour layer fading in. */
    fun <T> tourEnter(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(TOUR_ENTER_MS)

    /** The tour layer fading out. */
    fun <T> tourExit(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(TOUR_EXIT_MS)

    /** The spotlight cutout gliding and resizing from one target to the next. */
    fun <T> spotlight(): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = SPOTLIGHT_DAMPING, stiffness = SPOTLIGHT_STIFFNESS)

    /** The tour's callout gliding to its place beside the next target. */
    fun <T> callout(): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = CALLOUT_DAMPING, stiffness = CALLOUT_STIFFNESS)

    /** A step's text arriving (it fades in a moment after the old one starts to leave). */
    fun <T> stepIn(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(STEP_IN_MS, delayMillis = STEP_IN_DELAY_MS)

    /** A step's text leaving. */
    fun <T> stepOut(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(STEP_OUT_MS)

    /** A step's text sliding sideways as it changes. */
    fun <T> stepSlide(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(STEP_SLIDE_MS, easing = FastOutSlowInEasing)

    /** How far a step's text slides, as a fraction of its width. */
    val stepSlideFraction: Float get() = if (reduced) 0f else STEP_SLIDE_FRACTION

    /** Whether the spotlight's halo pulses; off with reduced motion. */
    val tourPulse: Boolean get() = !reduced

    /** One beat of the spotlight's pulse, out or back. */
    val tourPulseMs: Int get() = TOUR_PULSE_MS

    /** The halo's alpha at the start of a pulse; it fades to nothing as it grows. */
    val tourPulseAlpha: Float get() = TOUR_PULSE_ALPHA

    /**
     * Whether busy indicators (an indeterminate progress bar or spinner) move; off with reduced motion, where the note
     * beside them says it alone.
     */
    val busyIndicator: Boolean get() = !reduced

    /** Scale of a focused control. */
    val focusScale: Float get() = if (reduced) 1f else FOCUS_SCALE

    /**
     * How far the right stick scrolls per second at full tilt. It follows the stick directly, like a touch drag, so it
     * stays the same with reduced motion.
     */
    val stickScrollSpeed: Dp get() = STICK_SCROLL_DP_PER_SECOND.dp

    private companion object {
        const val QUICK_MS = 120
        const val STANDARD_MS = 220
        const val FOCUS_SCALE = 1.02f
        const val STICK_SCROLL_DP_PER_SECOND = 720
        const val TOUR_ENTER_MS = 380
        const val TOUR_EXIT_MS = 260
        const val SPOTLIGHT_DAMPING = 0.82f
        const val SPOTLIGHT_STIFFNESS = 260f
        const val CALLOUT_DAMPING = 0.85f
        const val CALLOUT_STIFFNESS = 300f
        const val STEP_IN_MS = 260
        const val STEP_IN_DELAY_MS = 70
        const val STEP_OUT_MS = 150
        const val STEP_SLIDE_MS = 340
        const val STEP_SLIDE_FRACTION = 0.2f
        const val TOUR_PULSE_MS = 1400
        const val TOUR_PULSE_ALPHA = 0.5f
    }
}

val LocalThorSmColors = staticCompositionLocalOf { ThorSmColors.Dark }
val LocalThorSmSpacing = staticCompositionLocalOf { ThorSmSpacing() }
val LocalThorSmShapes = staticCompositionLocalOf { ThorSmShapes() }
val LocalThorSmType = staticCompositionLocalOf { ThorSmType() }
val LocalThorSmMotion = staticCompositionLocalOf { ThorSmMotion() }

/** Token access: `ThorSmTheme.colors.ram`, `ThorSmTheme.spacing.md`, ... */
object ThorSmTheme {
    val colors: ThorSmColors
        @Composable @ReadOnlyComposable get() = LocalThorSmColors.current
    val spacing: ThorSmSpacing
        @Composable @ReadOnlyComposable get() = LocalThorSmSpacing.current
    val shapes: ThorSmShapes
        @Composable @ReadOnlyComposable get() = LocalThorSmShapes.current
    val type: ThorSmType
        @Composable @ReadOnlyComposable get() = LocalThorSmType.current
    val motion: ThorSmMotion
        @Composable @ReadOnlyComposable get() = LocalThorSmMotion.current
}

/** The app is dark like Command Panel's stock look; [darkTheme] = false is for previews and light-mode checks. */
@Composable
fun ThorSmTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val colors = if (darkTheme) ThorSmColors.Dark else ThorSmColors.Light
    // Live: turning animations off in the system's settings stops the motion without a restart.
    val reduced by rememberReducedMotion()
    val scheme = if (darkTheme) {
        darkColorScheme(primary = colors.accent, background = colors.bg, surface = colors.surface, onSurface = colors.textPrimary)
    } else {
        lightColorScheme(primary = colors.accent, background = colors.bg, surface = colors.surface, onSurface = colors.textPrimary)
    }
    CompositionLocalProvider(
        LocalThorSmColors provides colors,
        LocalThorSmMotion provides ThorSmMotion(reduced),
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
