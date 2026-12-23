package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

/**
 * Canvas fallback for Material 3 Expressive's wavy indicators. The app pins Material 3 1.2.1,
 * which predates LinearWavyProgressIndicator and CircularWavyProgressIndicator.
 *
 * [progress] is null during discovery and in-flight operations without a known total. Once a
 * fraction is available, the moving segment crossfades into the determinate wave. On completion,
 * the flattened track settles into a compact check badge.
 */
@Composable
fun GebetaWavyLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    isCompleted: Boolean = false,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    accessibilityLabel: String? = null,
    completionDescription: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalGebetaMotionScheme.current
    val targetProgress = progress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val completed = isCompleted || targetProgress == 1f
    val determinate = targetProgress != null || isCompleted
    val animatedProgress = animateFloatAsState(
        targetValue = if (completed) 1f else targetProgress ?: 0f,
        animationSpec = motion.defaultEffects(),
        label = "wavy-linear-progress-fraction"
    )
    val determinateMix = animateFloatAsState(
        targetValue = if (determinate) 1f else 0f,
        animationSpec = motion.fastEffects(),
        label = "wavy-linear-progress-mode"
    )
    val completionMix = animateFloatAsState(
        targetValue = if (completed) 1f else 0f,
        animationSpec = motion.defaultEffects(),
        label = "wavy-linear-progress-completion"
    )
    val waveAmplitude = animateFloatAsState(
        targetValue = if (motion.animationsEnabled && !completed) LINEAR_WAVE_AMPLITUDE_DP else 0f,
        animationSpec = motion.defaultEffects(),
        label = "wavy-linear-progress-amplitude"
    )
    val indicatorColor = animateColorAsState(
        targetValue = if (completed) scheme.primary else color,
        animationSpec = motion.defaultEffects(),
        label = "wavy-linear-progress-color"
    )
    val wavePhase = rememberWavyPhase(motion.systemAnimatorDurationScale)
    val determinatePath = remember { Path() }
    val indeterminatePath = remember { Path() }
    val strokeWidthPx = with(LocalDensity.current) { LINEAR_WAVE_STROKE_DP.dp.toPx() }
    val lineStroke = remember(strokeWidthPx) {
        Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
    }

    val defaultLabel = stringResource(R.string.wavy_progress_indicator_accessibility)
    val defaultCompletion = stringResource(R.string.wavy_progress_complete_accessibility)
    val activeDescription = accessibilityLabel ?: defaultLabel
    val doneDescription = completionDescription ?: defaultCompletion
    val semanticProgress = when {
        completed -> 1f
        targetProgress != null -> targetProgress
        else -> null
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(LINEAR_INDICATOR_HEIGHT_DP.dp)
            .semantics {
                contentDescription = if (completed) doneDescription else activeDescription
                progressBarRangeInfo = semanticProgress?.let {
                    ProgressBarRangeInfo(it, 0f..1f)
                } ?: ProgressBarRangeInfo.Indeterminate
                if (completed) liveRegion = LiveRegionMode.Polite
            }
    ) {
        val completeFraction = completionMix.value.coerceIn(0f, 1f)
        val visibleFraction = 1f - completeFraction
        val centerY = this.size.height / 2f
        val trackHeight = LINEAR_TRACK_WIDTH_DP.dp.toPx()
        val trackColorAlpha = (trackColor.alpha * visibleFraction).coerceIn(0f, 1f)
        drawRoundRect(
            color = trackColor.copy(alpha = trackColorAlpha),
            topLeft = Offset(0f, centerY - trackHeight / 2f),
            size = androidx.compose.ui.geometry.Size(this.size.width, trackHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f)
        )

        val phase = wavePhase?.value ?: 0f
        val amplitudePx = waveAmplitude.value.dp.toPx()
        val activeColor = indicatorColor.value
        val determinateLength = this.size.width * animatedProgress.value.coerceIn(0f, 1f)
        drawWavyLinearSegment(
            path = determinatePath,
            startX = 0f,
            endX = determinateLength,
            centerY = centerY,
            amplitudePx = amplitudePx,
            phase = phase,
            alpha = determinateMix.value * visibleFraction,
            color = activeColor,
            stroke = lineStroke
        )
        val movingSegmentWidth = this.size.width * LINEAR_INDETERMINATE_FRACTION
        val movingStart = if (motion.animationsEnabled) {
            -movingSegmentWidth + phase * (this.size.width + movingSegmentWidth)
        } else {
            this.size.width * 0.18f
        }
        drawWavyLinearSegment(
            path = indeterminatePath,
            startX = movingStart,
            endX = movingStart + movingSegmentWidth,
            centerY = centerY,
            amplitudePx = amplitudePx,
            phase = phase,
            alpha = (1f - determinateMix.value) * visibleFraction,
            color = activeColor,
            stroke = lineStroke
        )
        drawLinearCompletionBadge(
            center = Offset(this.size.width - LINEAR_BADGE_RADIUS_DP.dp.toPx(), centerY),
            radius = LINEAR_BADGE_RADIUS_DP.dp.toPx(),
            mix = completeFraction,
            badgeColor = indicatorColor.value,
            checkColor = scheme.onPrimary
        )
    }
}

/** Compact circular Canvas fallback for Material 3 Expressive's wavy ring indicator. */
@Composable
fun GebetaWavyCircularProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    isCompleted: Boolean = false,
    accessibilityLabel: String? = null,
    completionDescription: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalGebetaMotionScheme.current
    val targetProgress = progress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val completed = isCompleted || targetProgress == 1f
    val determinate = targetProgress != null || isCompleted
    val animatedProgress = animateFloatAsState(
        targetValue = if (completed) 1f else targetProgress ?: 0f,
        animationSpec = motion.defaultEffects(),
        label = "wavy-circular-progress-fraction"
    )
    val determinateMix = animateFloatAsState(
        targetValue = if (determinate) 1f else 0f,
        animationSpec = motion.fastEffects(),
        label = "wavy-circular-progress-mode"
    )
    val completionMix = animateFloatAsState(
        targetValue = if (completed) 1f else 0f,
        animationSpec = motion.defaultEffects(),
        label = "wavy-circular-progress-completion"
    )
    val waveAmplitude = animateFloatAsState(
        targetValue = if (motion.animationsEnabled && !completed) CIRCULAR_WAVE_AMPLITUDE_DP else 0f,
        animationSpec = motion.defaultEffects(),
        label = "wavy-circular-progress-amplitude"
    )
    val indicatorColor = animateColorAsState(
        targetValue = if (completed) scheme.primary else color,
        animationSpec = motion.defaultEffects(),
        label = "wavy-circular-progress-color"
    )
    val wavePhase = rememberWavyPhase(motion.systemAnimatorDurationScale)
    val determinatePath = remember { Path() }
    val indeterminatePath = remember { Path() }
    val strokeWidthPx = with(LocalDensity.current) { CIRCULAR_STROKE_DP.dp.toPx() }
    val maxAmplitudePx = with(LocalDensity.current) { CIRCULAR_WAVE_AMPLITUDE_DP.dp.toPx() }
    val lineStroke = remember(strokeWidthPx) {
        Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
    }

    val defaultLabel = stringResource(R.string.wavy_progress_indicator_accessibility)
    val defaultCompletion = stringResource(R.string.wavy_progress_complete_accessibility)
    val activeDescription = accessibilityLabel ?: defaultLabel
    val doneDescription = completionDescription ?: defaultCompletion
    val semanticProgress = when {
        completed -> 1f
        targetProgress != null -> targetProgress
        else -> null
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = if (completed) doneDescription else activeDescription
                progressBarRangeInfo = semanticProgress?.let {
                    ProgressBarRangeInfo(it, 0f..1f)
                } ?: ProgressBarRangeInfo.Indeterminate
                if (completed) liveRegion = LiveRegionMode.Polite
            }
    ) {
        val canvasSize = this.size
        val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
        val completeFraction = completionMix.value.coerceIn(0f, 1f)
        val visibleFraction = 1f - completeFraction
        val phase = wavePhase?.value ?: 0f
        val baseRadius = (canvasSize.minDimension / 2f - strokeWidthPx / 2f - maxAmplitudePx).coerceAtLeast(0f)
        val activeColor = indicatorColor.value
        val trackColor = activeColor.copy(alpha = activeColor.alpha * 0.2f * visibleFraction)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(center.x - baseRadius, center.y - baseRadius),
            size = androidx.compose.ui.geometry.Size(baseRadius * 2f, baseRadius * 2f),
            style = lineStroke
        )
        val determinateSweep = 360f * animatedProgress.value.coerceIn(0f, 1f)
        drawWavyCircularSegment(
            path = determinatePath,
            center = center,
            baseRadius = baseRadius,
            startAngleDegrees = -90f,
            sweepAngleDegrees = determinateSweep,
            amplitudePx = waveAmplitude.value.dp.toPx(),
            phase = phase,
            alpha = determinateMix.value * visibleFraction,
            color = activeColor,
            stroke = lineStroke
        )
        val indeterminateSweep = CIRCULAR_INDETERMINATE_SWEEP_DEGREES
        val indeterminateStart = if (motion.animationsEnabled) {
            -90f + phase * 360f
        } else {
            -90f
        }
        drawWavyCircularSegment(
            path = indeterminatePath,
            center = center,
            baseRadius = baseRadius,
            startAngleDegrees = indeterminateStart,
            sweepAngleDegrees = indeterminateSweep,
            amplitudePx = waveAmplitude.value.dp.toPx(),
            phase = phase,
            alpha = (1f - determinateMix.value) * visibleFraction,
            color = activeColor,
            stroke = lineStroke
        )
        drawCircularCompletionBadge(
            center = center,
            radius = canvasSize.minDimension * CIRCULAR_BADGE_RADIUS_FRACTION,
            mix = completeFraction,
            badgeColor = indicatorColor.value,
            checkColor = scheme.onPrimary
        )
    }
}

@Composable
private fun rememberWavyPhase(durationScale: Float): State<Float>? {
    if (durationScale <= 0f) return null
    val durationMillis = (WAVE_CYCLE_DURATION_MS * durationScale)
        .roundToInt()
        .coerceAtLeast(1)
    val transition = rememberInfiniteTransition(label = "wavy-progress-motion")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing)
        ),
        label = "wavy-progress-phase"
    )
}

private fun DrawScope.drawWavyLinearSegment(
    path: Path,
    startX: Float,
    endX: Float,
    centerY: Float,
    amplitudePx: Float,
    phase: Float,
    alpha: Float,
    color: Color,
    stroke: Stroke
) {
    val segmentLength = endX - startX
    if (segmentLength <= 0f || alpha <= 0f) return
    val waveLengthPx = LINEAR_WAVE_LENGTH_DP.dp.toPx()
    val stepCount = ceil(segmentLength / (waveLengthPx / LINEAR_WAVE_SAMPLES_PER_WAVE)).toInt()
        .coerceAtLeast(2)
    val phaseOffset = phase * TWO_PI
    path.reset()
    var step = 0
    while (step <= stepCount) {
        val fraction = step.toFloat() / stepCount
        val x = startX + segmentLength * fraction
        val wave = sin((x / waveLengthPx) * TWO_PI + phaseOffset)
        val y = centerY + wave * amplitudePx
        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        step++
    }
    drawPath(path, color.copy(alpha = (color.alpha * alpha).coerceIn(0f, 1f)), style = stroke)
}

private fun DrawScope.drawWavyCircularSegment(
    path: Path,
    center: Offset,
    baseRadius: Float,
    startAngleDegrees: Float,
    sweepAngleDegrees: Float,
    amplitudePx: Float,
    phase: Float,
    alpha: Float,
    color: Color,
    stroke: Stroke
) {
    if (sweepAngleDegrees <= 0f || baseRadius <= 0f || alpha <= 0f) return
    val arcLength = baseRadius * (sweepAngleDegrees * (PI.toFloat() / 180f))
    val waveLengthPx = CIRCULAR_WAVE_LENGTH_DP.dp.toPx()
    val stepCount = ceil(arcLength / (waveLengthPx / CIRCULAR_WAVE_SAMPLES_PER_WAVE)).toInt()
        .coerceAtLeast(8)
    val phaseOffset = phase * TWO_PI
    path.reset()
    var step = 0
    while (step <= stepCount) {
        val fraction = step.toFloat() / stepCount
        val angle = (startAngleDegrees + sweepAngleDegrees * fraction) * (PI.toFloat() / 180f)
        val localWavePhase = (arcLength * fraction / waveLengthPx) * TWO_PI + phaseOffset
        val radius = baseRadius + sin(localWavePhase) * amplitudePx
        val point = Offset(
            x = center.x + cos(angle) * radius,
            y = center.y + sin(angle) * radius
        )
        if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        step++
    }
    drawPath(path, color.copy(alpha = (color.alpha * alpha).coerceIn(0f, 1f)), style = stroke)
}

private fun DrawScope.drawLinearCompletionBadge(
    center: Offset,
    radius: Float,
    mix: Float,
    badgeColor: Color,
    checkColor: Color
) {
    if (mix <= 0f) return
    drawCircle(
        color = badgeColor.copy(alpha = (badgeColor.alpha * mix).coerceIn(0f, 1f)),
        radius = radius,
        center = center
    )
    drawCheckmark(center, radius * 0.78f, mix, checkColor)
}

private fun DrawScope.drawCircularCompletionBadge(
    center: Offset,
    radius: Float,
    mix: Float,
    badgeColor: Color,
    checkColor: Color
) {
    if (mix <= 0f) return
    drawCircle(
        color = badgeColor.copy(alpha = (badgeColor.alpha * mix).coerceIn(0f, 1f)),
        radius = radius,
        center = center
    )
    drawCheckmark(center, radius * 0.78f, mix, checkColor)
}

private fun DrawScope.drawCheckmark(center: Offset, scale: Float, alpha: Float, color: Color) {
    val tint = color.copy(alpha = (color.alpha * alpha).coerceIn(0f, 1f))
    val strokeWidth = (scale * 0.26f).coerceAtLeast(1.dp.toPx())
    drawLine(
        color = tint,
        start = Offset(center.x - scale * 0.43f, center.y + scale * 0.02f),
        end = Offset(center.x - scale * 0.12f, center.y + scale * 0.34f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tint,
        start = Offset(center.x - scale * 0.12f, center.y + scale * 0.34f),
        end = Offset(center.x + scale * 0.48f, center.y - scale * 0.36f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
}

@Composable
private fun WavyProgressPreviewContent() {
    val indeterminateLabel = stringResource(R.string.wavy_progress_preview_indeterminate)
    val determinateLabel = stringResource(R.string.wavy_progress_preview_determinate)
    val completeLabel = stringResource(R.string.wavy_progress_preview_completed)
    val linearLabel = stringResource(R.string.wavy_progress_preview_linear)
    val circularLabel = stringResource(R.string.wavy_progress_preview_circular)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(278.dp)
            .padding(20.dp)
    ) {
        Text(linearLabel, style = MaterialTheme.typography.labelMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(indeterminateLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
            GebetaWavyLinearProgress(
                progress = null,
                modifier = Modifier.weight(2f),
                accessibilityLabel = indeterminateLabel
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(determinateLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
            GebetaWavyLinearProgress(
                progress = 0.45f,
                modifier = Modifier.weight(2f),
                accessibilityLabel = determinateLabel
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(completeLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
            GebetaWavyLinearProgress(
                progress = 1f,
                modifier = Modifier.weight(2f),
                isCompleted = true,
                accessibilityLabel = completeLabel,
                completionDescription = completeLabel
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(circularLabel, style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GebetaWavyCircularProgress(progress = null, accessibilityLabel = indeterminateLabel)
            GebetaWavyCircularProgress(progress = 0.45f, accessibilityLabel = determinateLabel)
            GebetaWavyCircularProgress(
                progress = 1f,
                isCompleted = true,
                accessibilityLabel = completeLabel,
                completionDescription = completeLabel
            )
        }
    }
}

@Preview(name = "Wavy indicators · light", showBackground = true)
@Composable
private fun WavyProgressLightPreview() {
    GebetaBirrTheme(themeMode = "light") {
        WavyProgressPreviewContent()
    }
}

@Preview(
    name = "Wavy indicators · dark",
    showBackground = true,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun WavyProgressDarkPreview() {
    GebetaBirrTheme(themeMode = "dark") {
        WavyProgressPreviewContent()
    }
}

private const val WAVE_CYCLE_DURATION_MS = 1450
private const val LINEAR_INDICATOR_HEIGHT_DP = 20
private const val LINEAR_TRACK_WIDTH_DP = 4
private const val LINEAR_WAVE_STROKE_DP = 3
private const val LINEAR_WAVE_AMPLITUDE_DP = 2.2f
private const val LINEAR_WAVE_LENGTH_DP = 16
private const val LINEAR_WAVE_SAMPLES_PER_WAVE = 10
private const val LINEAR_INDETERMINATE_FRACTION = 0.34f
private const val LINEAR_BADGE_RADIUS_DP = 8f
private const val CIRCULAR_STROKE_DP = 2.6f
private const val CIRCULAR_WAVE_AMPLITUDE_DP = 1.25f
private const val CIRCULAR_WAVE_LENGTH_DP = 10
private const val CIRCULAR_WAVE_SAMPLES_PER_WAVE = 10
private const val CIRCULAR_INDETERMINATE_SWEEP_DEGREES = 112f
private const val CIRCULAR_BADGE_RADIUS_FRACTION = 0.31f
private const val TWO_PI = (2.0 * PI).toFloat()
