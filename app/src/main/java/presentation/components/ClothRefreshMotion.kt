package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.sin

internal enum class RefreshPhase {
    Idle,
    Pulling,
    Refreshing,
    Grabbing,
    Releasing
}

internal enum class RefreshReleaseKind {
    SnapBack,
    Failure,
    Success
}

internal const val REFRESH_PULL_THRESHOLD_DP = 96f
internal const val REFRESH_MAX_PAGE_PULL_DP = 190f
internal const val REFRESH_LOADING_HOLD_DP = 148f
internal const val REFRESH_YANK_END_DP = 54f
internal const val REFRESH_HAND_EXIT_EXTRA_DP = 112f
internal const val REFRESH_GRAB_DIP_DP = 7f
internal const val REFRESH_FAILURE_HAND_LIFT_DP = 32f
internal const val REFRESH_FAILURE_HAND_TILT_DEGREES = 7f
internal const val REFRESH_HAND_SWAY_AMPLITUDE_DP = 11f
internal const val REFRESH_HAND_MAX_TILT_DEGREES = 25f
internal const val REFRESH_HAND_SWAY_CYCLE_MILLIS = 1_000
internal const val REFRESH_MIN_LOADING_MILLIS = 800L
internal const val REFRESH_START_TIMEOUT_MILLIS = 1_500L
internal const val REFRESH_GRAB_DURATION_MILLIS = 250
internal const val REFRESH_YANK_DURATION_MILLIS = 350
internal const val REFRESH_REBOUND_DURATION_MILLIS = 500
internal const val REFRESH_REBOUND_STAGGER_STEP_MILLIS = 40
internal const val REFRESH_REBOUND_STAGGER_MAX_INDEX = 4
internal const val REFRESH_FAILURE_RELEASE_MILLIS = 260
internal const val REFRESH_STAGGERED_RELEASE_DURATION_MILLIS =
    REFRESH_YANK_DURATION_MILLIS + REFRESH_REBOUND_DURATION_MILLIS +
        REFRESH_REBOUND_STAGGER_STEP_MILLIS * REFRESH_REBOUND_STAGGER_MAX_INDEX

private const val MIN_DRAG_RESISTANCE = 0.36f
private const val MAX_DRAG_RESISTANCE = 0.78f
private const val YANK_OVERSHOOT_DP = -7f
private const val REBOUND_OVERSHOOT_START_FRACTION = 0.76f
private const val LOADING_TWO_PI = 6.2831855f

internal fun shouldStartElasticRefresh(
    phase: RefreshPhase,
    enabled: Boolean,
    isRefreshing: Boolean,
    requestPending: Boolean,
    pullDistancePx: Float,
    thresholdPx: Float
): Boolean = phase == RefreshPhase.Pulling &&
    enabled &&
    !isRefreshing &&
    !requestPending &&
    pullDistancePx >= thresholdPx

internal fun refreshPhaseAfterRelease(shouldRefresh: Boolean): RefreshPhase =
    if (shouldRefresh) RefreshPhase.Refreshing else RefreshPhase.Releasing

/** Resistance decreases with travel so each additional finger movement moves the page less. */
internal fun refreshDragResistance(pullDp: Float): Float {
    val fraction = (pullDp / REFRESH_MAX_PAGE_PULL_DP).coerceIn(0f, 1f)
    return MAX_DRAG_RESISTANCE - (MAX_DRAG_RESISTANCE - MIN_DRAG_RESISTANCE) * fraction
}

internal fun refreshPageOffsetDp(
    phase: RefreshPhase,
    pullDistanceDp: Float,
    heldDistanceDp: Float,
    releaseKind: RefreshReleaseKind,
    releaseProgress: Float
): Float = when (phase) {
    RefreshPhase.Idle -> 0f
    RefreshPhase.Pulling -> pullDistanceDp.coerceIn(0f, REFRESH_MAX_PAGE_PULL_DP)
    RefreshPhase.Refreshing,
    RefreshPhase.Grabbing -> heldDistanceDp.coerceIn(0f, REFRESH_MAX_PAGE_PULL_DP)
    RefreshPhase.Releasing -> when (releaseKind) {
        RefreshReleaseKind.Success -> successfulPageOffsetDp(heldDistanceDp, releaseProgress)
        RefreshReleaseKind.Failure,
        RefreshReleaseKind.SnapBack -> {
            val progress = easeOutCubic(releaseProgress.coerceIn(0f, 1f))
            heldDistanceDp.coerceAtLeast(0f) * (1f - progress)
        }
    }
}

internal fun successfulPageOffsetDp(heldDistanceDp: Float, releaseProgress: Float): Float {
    val elapsed = releaseProgress.coerceIn(0f, 1f) *
        REFRESH_STAGGERED_RELEASE_DURATION_MILLIS
    if (elapsed <= REFRESH_YANK_DURATION_MILLIS) {
        val yankProgress = elapsed / REFRESH_YANK_DURATION_MILLIS
        return lerp(heldDistanceDp, REFRESH_YANK_END_DP, easeOutCubic(yankProgress))
    }
    return reboundPageOffsetDp(elapsed - REFRESH_YANK_DURATION_MILLIS)
}

/** One small upward overshoot, followed by a quiet settle to the resting position. */
internal fun reboundPageOffsetDp(reboundElapsedMillis: Float): Float {
    val elapsed = reboundElapsedMillis.coerceIn(0f, REFRESH_REBOUND_DURATION_MILLIS.toFloat())
    val progress = elapsed / REFRESH_REBOUND_DURATION_MILLIS
    return if (progress <= REBOUND_OVERSHOOT_START_FRACTION) {
        val segment = progress / REBOUND_OVERSHOOT_START_FRACTION
        lerp(REFRESH_YANK_END_DP, YANK_OVERSHOOT_DP, easeOutCubic(segment))
    } else {
        val segment = (progress - REBOUND_OVERSHOOT_START_FRACTION) /
            (1f - REBOUND_OVERSHOOT_START_FRACTION)
        lerp(YANK_OVERSHOOT_DP, 0f, smoothStep(segment))
    }
}

internal fun refreshChildStaggerOffsetDp(
    phase: RefreshPhase,
    releaseKind: RefreshReleaseKind,
    releaseProgress: Float,
    index: Int
): Float {
    if (phase != RefreshPhase.Releasing || releaseKind != RefreshReleaseKind.Success) return 0f
    val elapsed = releaseProgress.coerceIn(0f, 1f) *
        REFRESH_STAGGERED_RELEASE_DURATION_MILLIS
    val reboundElapsed = elapsed - REFRESH_YANK_DURATION_MILLIS
    if (reboundElapsed <= 0f) return 0f

    val staggerDelay = index.coerceIn(0, REFRESH_REBOUND_STAGGER_MAX_INDEX) *
        REFRESH_REBOUND_STAGGER_STEP_MILLIS
    val parentOffset = reboundPageOffsetDp(reboundElapsed)
    val childOffset = reboundPageOffsetDp((reboundElapsed - staggerDelay).coerceAtLeast(0f))
    return childOffset - parentOffset
}

internal fun clothFoldExpansion(releaseProgress: Float): Float {
    val elapsed = releaseProgress.coerceIn(0f, 1f) *
        REFRESH_STAGGERED_RELEASE_DURATION_MILLIS
    if (elapsed <= REFRESH_YANK_DURATION_MILLIS) {
        return easeOutCubic(elapsed / REFRESH_YANK_DURATION_MILLIS)
    }
    val rebound = (elapsed - REFRESH_YANK_DURATION_MILLIS) /
        REFRESH_REBOUND_DURATION_MILLIS
    return 1f - smoothStep(rebound)
}

internal fun successHandLiftDp(heldDistanceDp: Float, releaseProgress: Float): Float {
    val elapsed = (releaseProgress.coerceIn(0f, 1f) *
        REFRESH_STAGGERED_RELEASE_DURATION_MILLIS).coerceAtMost(
        REFRESH_YANK_DURATION_MILLIS.toFloat()
    )
    val yank = easeOutCubic(elapsed / REFRESH_YANK_DURATION_MILLIS)
    return -(heldDistanceDp + REFRESH_HAND_EXIT_EXTRA_DP) * yank
}

internal fun loadingHandSwayDp(cycleProgress: Float): Float =
    REFRESH_HAND_SWAY_AMPLITUDE_DP * sin(LOADING_TWO_PI * cycleProgress.coerceIn(0f, 1f))

internal fun loadingHandTiltDegrees(cycleProgress: Float): Float =
    REFRESH_HAND_MAX_TILT_DEGREES * sin(
        LOADING_TWO_PI * cycleProgress.coerceIn(0f, 1f) + 1.5707964f
    )

internal fun loadingFingerRelaxation(cycleProgress: Float): Float =
    (0.5f + 0.5f * sin(LOADING_TWO_PI * cycleProgress.coerceIn(0f, 1f))).coerceIn(0f, 1f)

internal fun easeOutCubic(value: Float): Float {
    val clamped = value.coerceIn(0f, 1f)
    val inverse = 1f - clamped
    return 1f - inverse * inverse * inverse
}

private fun smoothStep(value: Float): Float {
    val clamped = value.coerceIn(0f, 1f)
    return clamped * clamped * (3f - 2f * clamped)
}

private fun lerp(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction.coerceIn(0f, 1f)

@Stable
internal class ClothRefreshMotionController {
    var phase by mutableStateOf(RefreshPhase.Idle)
    var releaseKind by mutableStateOf(RefreshReleaseKind.SnapBack)
    var pullDistancePx by mutableFloatStateOf(0f)
    var heldDistancePx by mutableFloatStateOf(0f)
    var showInternalFailure by mutableStateOf(false)
    var requestGeneration by mutableIntStateOf(0)

    var hasObservedRefresh by mutableStateOf(false)
    var refreshStartedAtMillis: Long = 0L
    var refreshRequestPending by mutableStateOf(false)

    val tetherRecoil = Animatable(0f)
    val indicatorPosition = Animatable(0f)
    val iconRotation = Animatable(0f)
    val completionRipple = Animatable(1f)
    val loadingCycle = Animatable(0f)
    val grabProgress = Animatable(0f)
    val releaseProgress = Animatable(0f)
}
