package com.gebetabirr.ethiopia.presentation.components

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val HOLD_TO_DELETE_DURATION_MILLIS = 1_500L
private const val HOLD_PROGRESS_FRAME_MILLIS = 16L
private const val HOLD_PROGRESS_DRAIN_MILLIS = 160
private const val HOLD_PROGRESS_ACCESSIBILITY_STEP_PERCENT = 25
private const val HOLD_PROGRESS_FILL_ALPHA = 0.86f

/**
 * Reusable destructive-action control. A physical press must stay down for the full hold duration;
 * early release drains the fill and never invokes [onHoldComplete]. Accessibility activation opens
 * the caller-provided standard confirmation flow instead of performing the destructive action.
 */
@Composable
fun GebetaHoldToDeleteButton(
    label: String,
    accessibilityDescription: String,
    holdInstruction: String,
    accessibilityActionLabel: String,
    progressStateDescription: (Int) -> String,
    onHoldComplete: () -> Unit,
    onAccessibleActivate: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalGebetaMotionScheme.current
    val hapticFeedback = LocalHapticFeedback.current
    val animationScope = rememberCoroutineScope()
    val holdProgress = remember { Animatable(0f) }
    val returnAnimationJob = remember { mutableStateOf<Job?>(null) }
    val latestOnHoldComplete = rememberUpdatedState(onHoldComplete)
    val latestOnAccessibleActivate = rememberUpdatedState(onAccessibleActivate)
    val latestProgressStateDescription = rememberUpdatedState(progressStateDescription)
    val latestHoldInstruction = rememberUpdatedState(holdInstruction)
    val latestAccessibilityDescription = rememberUpdatedState(accessibilityDescription)
    val latestAccessibilityActionLabel = rememberUpdatedState(accessibilityActionLabel)
    val latestAnimationDurationScale = rememberUpdatedState(motion.systemAnimatorDurationScale)
    val animationsEnabled = motion.animationsEnabled
    var isHolding by remember { mutableStateOf(false) }

    // Draw progress per frame, but only update the spoken state at quarter-step boundaries.
    val accessibleProgressPercent by remember {
        derivedStateOf {
            val percent = (holdProgress.value.coerceIn(0f, 1f) * 100f)
                .roundToInt()
                .coerceIn(0, 100)
            val step = HOLD_PROGRESS_ACCESSIBILITY_STEP_PERCENT
            (((percent + step / 2) / step) * step).coerceIn(0, 100)
        }
    }
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.55f }
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = latestAccessibilityDescription.value
                stateDescription = if (isHolding) {
                    latestProgressStateDescription.value(accessibleProgressPercent)
                } else {
                    latestHoldInstruction.value
                }
                onClick(label = latestAccessibilityActionLabel.value) {
                    if (!enabled) {
                        false
                    } else {
                        latestOnAccessibleActivate.value()
                        true
                    }
                }
                if (!enabled) disabled()
            }
            .pointerInput(enabled, animationsEnabled) {
                if (!enabled) return@pointerInput

                detectTapGestures(
                    onPress = {
                        returnAnimationJob.value?.cancel()
                        returnAnimationJob.value = null
                        holdProgress.snapTo(0f)
                        isHolding = true
                        val startedAtMillis = SystemClock.uptimeMillis()
                        var completed = false

                        suspend fun completeHold() {
                            if (completed) return
                            completed = true
                            holdProgress.snapTo(1f)
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnHoldComplete.value()
                        }

                        try {
                            coroutineScope {
                                val progressJob = launch {
                                    while (isActive) {
                                        val elapsedMillis =
                                            SystemClock.uptimeMillis() - startedAtMillis
                                        holdProgress.snapTo(holdToDeleteProgress(elapsedMillis))
                                        if (isHoldToDeleteComplete(elapsedMillis)) {
                                            completeHold()
                                            break
                                        }
                                        delay(HOLD_PROGRESS_FRAME_MILLIS)
                                    }
                                }

                                try {
                                    tryAwaitRelease()
                                } finally {
                                    progressJob.cancelAndJoin()
                                }
                            }

                            // Include a release that lands at the threshold before the next
                            // progress frame gets scheduled; never require an extra frame.
                            val elapsedAtRelease = SystemClock.uptimeMillis() - startedAtMillis
                            if (isHoldToDeleteComplete(elapsedAtRelease)) completeHold()
                        } finally {
                            isHolding = false
                            if (!completed) {
                                returnAnimationJob.value = animationScope.launch {
                                    val durationScale = latestAnimationDurationScale.value
                                    if (durationScale > 0f) {
                                        val scaledDurationMillis =
                                            (HOLD_PROGRESS_DRAIN_MILLIS * durationScale)
                                                .roundToInt()
                                                .coerceAtLeast(1)
                                        holdProgress.animateTo(
                                            targetValue = 0f,
                                            animationSpec = tween(scaledDurationMillis)
                                        )
                                    } else {
                                        holdProgress.snapTo(0f)
                                    }
                                }
                            }
                        }
                    }
                )
            },
        shape = shape,
        color = colors.surfaceVariant,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.48f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .drawBehind {
                    val currentProgress = holdProgress.value.coerceIn(0f, 1f)
                    if (currentProgress > 0f) {
                        val progressWidth = size.width * currentProgress
                        val startX = if (layoutDirection == LayoutDirection.Ltr) {
                            0f
                        } else {
                            size.width - progressWidth
                        }
                        drawRoundRect(
                            color = colors.errorContainer.copy(alpha = HOLD_PROGRESS_FILL_ALPHA),
                            topLeft = Offset(x = startX, y = 0f),
                            size = Size(width = progressWidth, height = size.height),
                            cornerRadius = CornerRadius(14.dp.toPx())
                        )
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

internal fun holdToDeleteProgress(elapsedMillis: Long): Float =
    (elapsedMillis.coerceAtLeast(0L).toFloat() / HOLD_TO_DELETE_DURATION_MILLIS)
        .coerceIn(0f, 1f)

internal fun isHoldToDeleteComplete(elapsedMillis: Long): Boolean =
    elapsedMillis >= HOLD_TO_DELETE_DURATION_MILLIS
