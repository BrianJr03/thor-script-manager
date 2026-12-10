package jr.brian.thorsm.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import jr.brian.thorsm.R
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * The tour's callout: the step's text (sliding in the direction of travel), the buttons it teaches, step dots, and
 * Skip / Back / Next buttons for touch with the gamepad's A / B / Y hints under them.
 */
@Composable
fun TourCallout(
    steps: List<TourStep>,
    index: Int,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val motion = ThorSmTheme.motion
    val shape = ThorSmTheme.shapes.dialog
    val lastStep = index == steps.lastIndex
    Column(
        modifier
            .background(colors.bg, shape)
            .border(spacing.border, colors.border, shape)
            .padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        AnimatedContent(
            targetState = index,
            // Takes what's left once the buttons and hints are placed, and scrolls when that's too little.
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                val fraction = motion.stepSlideFraction
                (fadeIn(motion.stepIn()) + slideInHorizontally(motion.stepSlide()) { (dir * it * fraction).toInt() }) togetherWith
                    (fadeOut(motion.stepOut()) + slideOutHorizontally(motion.stepSlide()) { (-dir * it * fraction).toInt() }) using
                    SizeTransform(clip = false)
            },
            label = "tourStep",
        ) { i -> TourStepText(steps[i.coerceIn(0, steps.lastIndex)]) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            StepDots(index, steps.size, Modifier.weight(1f))
            if (!lastStep) ThorButton(stringResource(R.string.tour_skip), onSkip)
            if (index > 0) ThorButton(stringResource(R.string.tour_back), onBack)
            ThorButton(stringResource(if (lastStep) R.string.tour_done else R.string.tour_next), onNext, kind = ButtonKind.Primary)
        }
        GamepadHints(tourHints(lastStep, canGoBack = index > 0))
    }
}

/** A / B / Y as the tour uses them on this step. */
@Composable
private fun tourHints(lastStep: Boolean, canGoBack: Boolean): List<GamepadHint> = listOfNotNull(
    GamepadHint(stringResource(R.string.glyph_a), stringResource(if (lastStep) R.string.tour_done else R.string.tour_next)),
    GamepadHint(stringResource(R.string.glyph_b), stringResource(if (canGoBack) R.string.tour_back else R.string.tour_close)),
    GamepadHint(stringResource(R.string.glyph_y), stringResource(R.string.tour_skip)).takeIf { !lastStep },
)

@Composable
private fun TourStepText(step: TourStep, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        step.section?.let { Text(stringResource(it.labelRes), style = ThorSmTheme.type.label, color = colors.accent) }
        Text(stringResource(step.titleRes), style = ThorSmTheme.type.title, color = colors.textPrimary)
        Text(stringResource(step.bodyRes), style = ThorSmTheme.type.body, color = colors.textSecondary)
        if (step.controls.isNotEmpty()) {
            GamepadHints(
                step.controls.map { GamepadHint(stringResource(it.glyphRes), stringResource(it.labelRes)) },
                Modifier.padding(top = spacing.xs),
            )
        }
    }
}

/** One dot per step, the current one in the accent; read out as "Step 2 of 5". */
@Composable
private fun StepDots(index: Int, count: Int, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val description = stringResource(R.string.tour_step_count, index + 1, count)
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            Box(Modifier.size(spacing.tourStepDot).background(if (i == index) colors.accent else colors.surfaceHigh, ThorSmTheme.shapes.pill))
        }
    }
}

@ThemePreviews
@Composable
private fun TourCalloutFirstStepPreview() {
    PreviewSurface {
        TourCallout(TOUR_STEPS, 0, {}, {}, {}, Modifier.width(ThorSmTheme.spacing.tourCalloutWidth))
    }
}

@ThemePreviews
@Composable
private fun TourCalloutLastStepPreview() {
    PreviewSurface {
        TourCallout(TOUR_STEPS, TOUR_STEPS.lastIndex, {}, {}, {}, Modifier.width(ThorSmTheme.spacing.tourCalloutWidth))
    }
}
