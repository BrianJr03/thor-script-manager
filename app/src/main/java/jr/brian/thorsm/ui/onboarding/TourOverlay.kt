package jr.brian.thorsm.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toSize
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlin.math.min

/**
 * Hosts the onboarding tour over [content] (the top screen). While the tour runs, [content]'s [tourTarget]s report
 * where they are; while it shows ([TourUiState.visible]) a spotlight and callout cover everything and the gamepad
 * drives the tour ([onboardingControls]) from a preview handler around both, so nothing underneath sees a key.
 *
 * Focus stays where it was: the tour traps it by swallowing the D-pad rather than taking it, so when the tour ends
 * the same control still has it. Only when [content] has no focus (nothing was focused, or a step's section change
 * removed the focused control) does the tour layer take focus, so keys still reach it; the screen puts focus back
 * when the tour ends (TopScreen does, see its `tourActive`).
 */
@Composable
fun TourHost(
    state: TourUiState,
    onIntent: (TourIntent) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val targets = remember { TourTargets() }
    var contentHasFocus by remember { mutableStateOf(false) }
    val next = { onIntent(TourIntent.Next) }
    val back = { onIntent(TourIntent.Back) }
    val skip = { onIntent(TourIntent.Skip) }
    val lit = state.currentStep?.spot?.takeIf { state.visible }
    SideEffect { targets.lit = lit }
    Box(modifier.onboardingControls(enabled = state.visible, onNext = next, onBack = back, onSkip = skip)) {
        CompositionLocalProvider(LocalTourTargets provides targets.takeIf { state.running }) {
            Box(Modifier.onFocusChanged { contentHasFocus = it.hasFocus }) { content() }
        }
        TourOverlay(
            steps = state.steps,
            stepIndex = state.stepIndex.takeIf { state.visible },
            targets = targets,
            takeFocus = !contentHasFocus,
            onNext = next,
            onBack = back,
            onSkip = skip,
        )
        OnboardingBackHandler(generation = state.stepIndex ?: NOT_RUNNING, enabled = state.visible, onBack = back)
    }
}

/**
 * The tour layer. [stepIndex] null hides it (it fades out, still showing the last step). With [takeFocus] it takes
 * focus itself, so the gamepad keeps reaching the tour when nothing underneath has focus.
 */
@Composable
private fun TourOverlay(
    steps: List<TourStep>,
    stepIndex: Int?,
    targets: TourTargets,
    takeFocus: Boolean,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
) {
    val motion = ThorSmTheme.motion
    // Keeps showing the last step while the layer fades out.
    val last = remember { IntArray(1) }
    val index = stepIndex?.also { last[0] = it } ?: last[0]
    if (steps.isEmpty()) return
    AnimatedVisibility(
        visible = stepIndex != null,
        enter = fadeIn(motion.tourEnter()),
        exit = fadeOut(motion.tourExit()),
    ) {
        TourLayer(steps, index.coerceIn(0, steps.lastIndex), targets, takeFocus, onNext, onBack, onSkip)
    }
}

@Composable
private fun TourLayer(
    steps: List<TourStep>,
    index: Int,
    targets: TourTargets,
    takeFocus: Boolean,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
) {
    val step = steps[index]
    val density = LocalDensity.current
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    var origin by remember { mutableStateOf(Offset.Zero) }
    var layerSize by remember { mutableStateOf(IntSize.Zero) }
    // The callout's area, inside the system bars.
    var areaOrigin by remember { mutableStateOf(Offset.Zero) }
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    var calloutSize by remember { mutableStateOf(IntSize.Zero) }
    val metrics = with(density) {
        TourMetrics(spacing.tourCalloutGap.toPx(), spacing.tourCalloutMargin.toPx(), spacing.spotlightMinHeight.toPx())
    }
    val holePadding = with(density) { spacing.spotlightPadding.toPx() }
    // Unbounded until the area is measured.
    val calloutMaxHeight = if (areaSize.height <= 0) Dp.Infinity else with(density) {
        (areaSize.height - 2 * metrics.margin).coerceAtLeast(0f).toDp()
    }
    val calloutWidth = min(with(density) { spacing.tourCalloutWidth.toPx() }, areaSize.width - 2 * metrics.margin).coerceAtLeast(0f)

    // The spot in the callout area's coordinates; a spot that isn't on screen falls back to a centered callout.
    val spot = step.spot
    val hole = spot?.let(targets::visibleRectOf)?.translate(-areaOrigin)?.inflate(holePadding)
    val placement = placeCallout(
        hole = hole,
        inPane = spot?.inPane ?: true,
        layer = areaSize.toSize(),
        callout = Size(calloutWidth, calloutSize.height.toFloat()),
        metrics = metrics,
    )
    val spotlightHole = placement.hole?.translate(areaOrigin - origin)
    LaunchedEffect(spot, hole == null) {
        if (spot != null && hole == null) AppLog.d(TAG) { "step $index: $spot isn't on screen, centered callout" }
    }

    // Placed without animation the first time (it's hidden until then), then springs along.
    val calloutAnim = remember { Animatable(IntOffset.Zero, IntOffset.VectorConverter) }
    var placed by remember { mutableStateOf(false) }
    val calloutTarget = placement.callout.round()
    LaunchedEffect(calloutTarget, calloutSize) {
        if (calloutSize == IntSize.Zero || areaSize == IntSize.Zero) return@LaunchedEffect
        if (!placed) {
            calloutAnim.snapTo(calloutTarget)
            placed = true
        } else {
            calloutAnim.animateTo(calloutTarget, motion.callout())
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(takeFocus) {
        if (takeFocus) runCatching { focus.requestFocus() }.onFailure { AppLog.w(TAG, it) { "the tour can't take focus" } }
    }
    Box(
        Modifier
            .fillMaxSize()
            .testTag(TourTags.LAYER)
            .onGloballyPositioned { origin = it.positionInRoot(); layerSize = it.size }
            .focusRequester(focus)
            .focusable()
            // Taps outside the callout don't reach the screen underneath.
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
    ) {
        TourSpotlight(spotlightHole, layerSize)
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .onGloballyPositioned { areaOrigin = it.positionInRoot(); areaSize = it.size },
        ) {
            TourCallout(
                steps = steps,
                index = index,
                onNext = onNext,
                onBack = onBack,
                onSkip = onSkip,
                modifier = Modifier
                    .testTag(TourTags.CALLOUT)
                    .offset { calloutAnim.value }
                    .width(with(density) { calloutWidth.toDp() })
                    // At a large font size the callout never runs off screen; its text scrolls instead.
                    .heightIn(max = calloutMaxHeight)
                    .onSizeChanged { calloutSize = it }
                    .graphicsLayer { alpha = if (placed) 1f else 0f },
            )
        }
    }
}

@ThemePreviews
@Composable
private fun TourHostPreview() {
    PreviewSurface {
        TourHost(TourUiState(stepIndex = 1, gate = TourGate(storageReady = true)), onIntent = {}) {
            Box(
                Modifier
                    .tourTarget(TourSpot.RAIL)
                    .width(ThorSmTheme.spacing.railWidth)
                    .height(ThorSmTheme.spacing.chartHeight)
                    .background(ThorSmTheme.colors.rail),
            )
        }
    }
}

/** Test tags for the tour, `section.kind.id` (see FocusOrderTestKit in the unit tests). */
object TourTags {
    const val LAYER = "tour.layer.overlay"
    const val CALLOUT = "tour.card.callout"
}

private const val TAG = "Tour"
private const val NOT_RUNNING = -1
