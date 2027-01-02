package com.gebetabirr.ethiopia.presentation.components

import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val RefreshThreshold = REFRESH_PULL_THRESHOLD_DP.dp
private val RefreshIndicatorRadius = 19.dp
private val RefreshIndicatorRestingOffset = 52.dp
private val RefreshIndicatorIconSize = 22.dp
private val RefreshAnimationOverlayHeight = 232.dp
private val RefreshErrorBannerTop = 72.dp
private const val CLASSIC_MAX_PULL_MULTIPLIER = 1.65f
private const val CLASSIC_DRAG_RESISTANCE = 0.76f
private const val REFRESH_CLASSIC_SPIN_MILLIS = 900
private const val REFRESH_CLASSIC_RIPPLE_MILLIS = 300
private const val REFRESH_PULL_SETTLE_STIFFNESS = 400f
private const val REFRESH_PULL_SETTLE_DAMPING = 0.55f

internal val LocalClothRefreshMotionController =
    staticCompositionLocalOf<ClothRefreshMotionController?> { null }

/**
 * A top-of-list nested-scroll refresh container. The existing edge-only gesture and haptic stay
 * shared by the cloth and classic styles; only their presentation differs.
 */
@Composable
fun GebetaElasticRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    refreshFailed: Boolean = false,
    refreshFailureMessage: String? = null,
    onRetry: () -> Unit = onRefresh,
    playfulRefreshEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { RefreshThreshold.toPx() }
    val maxPullPx = with(density) {
        if (playfulRefreshEnabled) {
            REFRESH_MAX_PAGE_PULL_DP.dp.toPx()
        } else {
            thresholdPx * CLASSIC_MAX_PULL_MULTIPLIER
        }
    }
    val indicatorRadiusPx = with(density) { RefreshIndicatorRadius.toPx() }
    val restingOffsetPx = with(density) { RefreshIndicatorRestingOffset.toPx() }
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val motion = LocalGebetaMotionScheme.current
    val latestEnabled = rememberUpdatedState(enabled)
    val latestIsRefreshing = rememberUpdatedState(isRefreshing)
    val latestRefreshFailed = rememberUpdatedState(refreshFailed)
    val latestOnRefresh = rememberUpdatedState(onRefresh)
    val latestOnRetry = rememberUpdatedState(onRetry)
    val controller = remember { ClothRefreshMotionController() }
    val refreshActionLabel = stringResource(R.string.refresh_action)
    val defaultFailureMessage = stringResource(R.string.refresh_default_error)

    var thresholdHapticPlayed by remember { mutableStateOf(false) }
    var legacyObservedRefresh by remember { mutableStateOf(isRefreshing) }
    var legacyIndicatorVisible by remember { mutableStateOf(isRefreshing) }

    fun beginRefresh(releasedDistancePx: Float, refreshAction: () -> Unit): Boolean {
        if (
            !latestEnabled.value ||
            controller.phase !in setOf(RefreshPhase.Idle, RefreshPhase.Pulling) ||
            latestIsRefreshing.value ||
            controller.refreshRequestPending
        ) {
            return false
        }

        controller.pullDistancePx = 0f
        controller.heldDistancePx = if (playfulRefreshEnabled && motion.animationsEnabled) {
            max(releasedDistancePx, with(density) { REFRESH_LOADING_HOLD_DP.dp.toPx() })
        } else {
            0f
        }
        controller.phase = RefreshPhase.Refreshing
        controller.releaseKind = RefreshReleaseKind.SnapBack
        controller.refreshRequestPending = true
        controller.hasObservedRefresh = false
        controller.refreshStartedAtMillis = SystemClock.uptimeMillis()
        controller.showInternalFailure = false
        controller.requestGeneration += 1
        thresholdHapticPlayed = false

        if (!playfulRefreshEnabled && motion.animationsEnabled) {
            legacyIndicatorVisible = true
            scope.launch {
                coroutineScope {
                    launch {
                        controller.tetherRecoil.snapTo(releasedDistancePx)
                        controller.tetherRecoil.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = REFRESH_PULL_SETTLE_DAMPING,
                                stiffness = REFRESH_PULL_SETTLE_STIFFNESS
                            )
                        )
                    }
                    launch {
                        controller.indicatorPosition.snapTo(
                            if (releasedDistancePx > 0f) indicatorRadiusPx + releasedDistancePx else 0f
                        )
                        controller.indicatorPosition.animateTo(
                            targetValue = restingOffsetPx,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f)
                        )
                    }
                }
            }
        }
        refreshAction()
        return true
    }

    suspend fun finishPull(): Boolean {
        if (controller.phase != RefreshPhase.Pulling || controller.pullDistancePx <= 0f) return false
        val releasedDistance = controller.pullDistancePx
        val shouldRefresh = shouldStartElasticRefresh(
            phase = controller.phase,
            enabled = latestEnabled.value,
            isRefreshing = latestIsRefreshing.value,
            requestPending = controller.refreshRequestPending,
            pullDistancePx = releasedDistance,
            thresholdPx = thresholdPx
        )
        controller.pullDistancePx = 0f
        thresholdHapticPlayed = false

        if (shouldRefresh) {
            beginRefresh(releasedDistance, latestOnRefresh.value)
            return true
        }

        controller.heldDistancePx = releasedDistance
        controller.releaseKind = RefreshReleaseKind.SnapBack
        controller.phase = RefreshPhase.Releasing
        controller.releaseProgress.snapTo(0f)
        if (playfulRefreshEnabled && motion.animationsEnabled) {
            controller.releaseProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f)
            )
        } else if (!playfulRefreshEnabled && motion.animationsEnabled) {
            coroutineScope {
                launch {
                    controller.tetherRecoil.snapTo(releasedDistance)
                    controller.tetherRecoil.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = REFRESH_PULL_SETTLE_DAMPING,
                            stiffness = REFRESH_PULL_SETTLE_STIFFNESS
                        )
                    )
                }
                launch {
                    controller.indicatorPosition.snapTo(indicatorRadiusPx + releasedDistance)
                    controller.indicatorPosition.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = REFRESH_PULL_SETTLE_DAMPING,
                            stiffness = REFRESH_PULL_SETTLE_STIFFNESS
                        )
                    )
                }
            }
        }
        controller.phase = RefreshPhase.Idle
        controller.heldDistancePx = 0f
        return true
    }

    suspend fun finishSuccessfulRefresh() {
        if (controller.phase != RefreshPhase.Refreshing) return
        if (!playfulRefreshEnabled || !motion.animationsEnabled) {
            controller.phase = RefreshPhase.Idle
            controller.heldDistancePx = 0f
            controller.refreshRequestPending = false
            controller.hasObservedRefresh = false
            return
        }

        controller.phase = RefreshPhase.Grabbing
        controller.grabProgress.snapTo(0f)
        controller.grabProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = REFRESH_GRAB_DURATION_MILLIS,
                easing = FastOutSlowInEasing
            )
        )
        if (controller.phase != RefreshPhase.Grabbing) return

        controller.phase = RefreshPhase.Releasing
        controller.releaseKind = RefreshReleaseKind.Success
        controller.releaseProgress.snapTo(0f)
        controller.releaseProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = REFRESH_STAGGERED_RELEASE_DURATION_MILLIS,
                easing = LinearEasing
            )
        )
        controller.phase = RefreshPhase.Idle
        controller.heldDistancePx = 0f
        controller.refreshRequestPending = false
        controller.hasObservedRefresh = false
    }

    suspend fun finishFailedRefresh() {
        if (controller.phase != RefreshPhase.Refreshing) return
        controller.showInternalFailure = true
        controller.phase = RefreshPhase.Releasing
        controller.releaseKind = RefreshReleaseKind.Failure
        controller.releaseProgress.snapTo(0f)
        if (playfulRefreshEnabled && motion.animationsEnabled) {
            controller.releaseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = REFRESH_FAILURE_RELEASE_MILLIS,
                    easing = FastOutSlowInEasing
                )
            )
        }
        controller.phase = RefreshPhase.Idle
        controller.heldDistancePx = 0f
        controller.refreshRequestPending = false
        controller.hasObservedRefresh = false
    }

    LaunchedEffect(isRefreshing, refreshFailed, controller.requestGeneration) {
        if (isRefreshing) {
            if (controller.phase == RefreshPhase.Idle || controller.phase == RefreshPhase.Pulling) {
                controller.phase = RefreshPhase.Refreshing
                controller.heldDistancePx = if (playfulRefreshEnabled && motion.animationsEnabled) {
                    with(density) { REFRESH_LOADING_HOLD_DP.dp.toPx() }
                } else {
                    0f
                }
            }
            if (!controller.hasObservedRefresh) {
                controller.refreshStartedAtMillis = SystemClock.uptimeMillis()
            }
            controller.hasObservedRefresh = true
            controller.refreshRequestPending = false
            controller.showInternalFailure = false
            return@LaunchedEffect
        }

        if (controller.phase != RefreshPhase.Refreshing) return@LaunchedEffect
        if (refreshFailed && controller.hasObservedRefresh) {
            finishFailedRefresh()
            return@LaunchedEffect
        }

        if (!controller.hasObservedRefresh) {
            if (!controller.refreshRequestPending) return@LaunchedEffect
            delay(REFRESH_START_TIMEOUT_MILLIS)
            if (
                controller.phase == RefreshPhase.Refreshing &&
                controller.refreshRequestPending &&
                !latestIsRefreshing.value
            ) {
                controller.showInternalFailure = true
                controller.phase = RefreshPhase.Releasing
                controller.releaseKind = RefreshReleaseKind.SnapBack
                controller.releaseProgress.snapTo(0f)
                if (playfulRefreshEnabled && motion.animationsEnabled) {
                    controller.releaseProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(REFRESH_FAILURE_RELEASE_MILLIS)
                    )
                }
                controller.phase = RefreshPhase.Idle
                controller.heldDistancePx = 0f
                controller.refreshRequestPending = false
                legacyIndicatorVisible = false
            }
            return@LaunchedEffect
        }

        val minimumLoadingRemaining =
            REFRESH_MIN_LOADING_MILLIS -
                (SystemClock.uptimeMillis() - controller.refreshStartedAtMillis)
        if (!refreshFailed && minimumLoadingRemaining > 0L) delay(minimumLoadingRemaining)
        if (controller.phase != RefreshPhase.Refreshing || latestIsRefreshing.value) {
            return@LaunchedEffect
        }
        if (latestRefreshFailed.value) finishFailedRefresh() else finishSuccessfulRefresh()
    }

    LaunchedEffect(controller.phase, playfulRefreshEnabled, motion.animationsEnabled) {
        if (controller.phase == RefreshPhase.Refreshing && playfulRefreshEnabled && motion.animationsEnabled) {
            controller.loadingCycle.snapTo(0f)
            while (isActive && controller.phase == RefreshPhase.Refreshing) {
                controller.loadingCycle.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = REFRESH_HAND_SWAY_CYCLE_MILLIS,
                        easing = LinearEasing
                    )
                )
                controller.loadingCycle.snapTo(0f)
            }
        } else {
            controller.loadingCycle.snapTo(0f)
        }
    }

    LaunchedEffect(isRefreshing, motion.animationsEnabled) {
        if (!motion.animationsEnabled) {
            legacyIndicatorVisible = false
            legacyObservedRefresh = false
            controller.iconRotation.snapTo(0f)
            controller.indicatorPosition.snapTo(0f)
            controller.tetherRecoil.snapTo(0f)
            return@LaunchedEffect
        }

        if (isRefreshing) {
            legacyObservedRefresh = true
            legacyIndicatorVisible = true
            coroutineScope {
                launch {
                    if (controller.indicatorPosition.value == 0f) {
                        controller.indicatorPosition.animateTo(
                            targetValue = restingOffsetPx,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f)
                        )
                    }
                }
                launch {
                    while (isActive) {
                        controller.iconRotation.animateTo(
                            targetValue = 360f,
                            animationSpec = tween(
                                durationMillis = REFRESH_CLASSIC_SPIN_MILLIS,
                                easing = LinearEasing
                            )
                        )
                        controller.iconRotation.snapTo(0f)
                    }
                }
            }
        } else if (legacyObservedRefresh) {
            legacyObservedRefresh = false
            legacyIndicatorVisible = true
            coroutineScope {
                launch {
                    val angle = controller.iconRotation.value % 360f
                    val nearestZero = if (angle <= 180f) {
                        controller.iconRotation.value - angle
                    } else {
                        controller.iconRotation.value + (360f - angle)
                    }
                    controller.iconRotation.animateTo(
                        targetValue = nearestZero,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
                    )
                    controller.iconRotation.snapTo(0f)
                }
                launch {
                    controller.completionRipple.snapTo(0f)
                    controller.completionRipple.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = REFRESH_CLASSIC_RIPPLE_MILLIS,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
                launch {
                    controller.indicatorPosition.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 520f)
                    )
                }
            }
            legacyIndicatorVisible = false
        }
    }

    LaunchedEffect(enabled, isRefreshing) {
        if (!enabled && !isRefreshing && controller.phase != RefreshPhase.Idle) {
            controller.phase = RefreshPhase.Idle
            controller.pullDistancePx = 0f
            controller.heldDistancePx = 0f
            controller.refreshRequestPending = false
            controller.hasObservedRefresh = false
            thresholdHapticPlayed = false
            legacyIndicatorVisible = false
            controller.showInternalFailure = false
            controller.tetherRecoil.snapTo(0f)
            controller.indicatorPosition.snapTo(0f)
            controller.releaseProgress.snapTo(0f)
        }
    }

    DisposableEffect(controller) {
        onDispose {
            controller.phase = RefreshPhase.Idle
            controller.pullDistancePx = 0f
            controller.heldDistancePx = 0f
            controller.refreshRequestPending = false
            controller.hasObservedRefresh = false
        }
    }

    val nestedScrollConnection = remember(
        thresholdPx,
        maxPullPx,
        indicatorRadiusPx,
        restingOffsetPx,
        playfulRefreshEnabled
    ) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (controller.phase != RefreshPhase.Pulling) return Offset.Zero
                if (
                    available.y >= 0f ||
                    abs(available.x) > abs(available.y) ||
                    controller.pullDistancePx <= 0f
                ) {
                    return Offset.Zero
                }

                val currentPullDp = controller.pullDistancePx / density.density
                val resistance = if (playfulRefreshEnabled) {
                    refreshDragResistance(currentPullDp)
                } else {
                    CLASSIC_DRAG_RESISTANCE
                }
                val rawUpwardDistance = -available.y
                val consumedDistance = min(rawUpwardDistance, controller.pullDistancePx / resistance)
                controller.pullDistancePx =
                    (controller.pullDistancePx - consumedDistance * resistance).coerceAtLeast(0f)
                if (controller.pullDistancePx == 0f) {
                    controller.phase = RefreshPhase.Idle
                    thresholdHapticPlayed = false
                }
                return Offset(x = 0f, y = -consumedDistance)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (
                    source != NestedScrollSource.UserInput ||
                    (controller.phase != RefreshPhase.Idle && controller.phase != RefreshPhase.Pulling) ||
                    available.y <= 0f ||
                    abs(available.x) > abs(available.y) ||
                    !latestEnabled.value ||
                    latestIsRefreshing.value ||
                    controller.refreshRequestPending
                ) {
                    return Offset.Zero
                }

                if (controller.phase == RefreshPhase.Idle) {
                    controller.phase = RefreshPhase.Pulling
                    thresholdHapticPlayed = false
                }
                val previousDistance = controller.pullDistancePx
                val resistance = if (playfulRefreshEnabled) {
                    refreshDragResistance(previousDistance / density.density)
                } else {
                    CLASSIC_DRAG_RESISTANCE
                }
                controller.pullDistancePx = (previousDistance + available.y * resistance)
                    .coerceAtMost(maxPullPx)
                if (
                    !thresholdHapticPlayed &&
                    previousDistance < thresholdPx &&
                    controller.pullDistancePx >= thresholdPx
                ) {
                    thresholdHapticPlayed = true
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                return Offset(x = 0f, y = available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val released = finishPull()
                return if (released) Velocity(x = 0f, y = available.y) else Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val released = finishPull()
                return if (released) Velocity(x = 0f, y = available.y) else Velocity.Zero
            }
        }
    }

    val canAccessibilityRefresh = enabled &&
        !isRefreshing &&
        controller.phase == RefreshPhase.Idle &&
        !controller.refreshRequestPending

    val failureVisible = refreshFailed || controller.showInternalFailure
    val failureText = refreshFailureMessage?.takeIf(String::isNotBlank) ?: defaultFailureMessage
    val showLegacyIndicator = !playfulRefreshEnabled && motion.animationsEnabled && (
        controller.phase != RefreshPhase.Idle ||
            legacyIndicatorVisible ||
            isRefreshing ||
            controller.refreshRequestPending
        )

    Box(
        modifier = modifier
            .nestedScroll(nestedScrollConnection)
            .clipToBounds()
            .background(MaterialTheme.colorScheme.background)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(label = refreshActionLabel) {
                        if (canAccessibilityRefresh) {
                            beginRefresh(0f, latestOnRefresh.value)
                        } else {
                            false
                        }
                    }
                )
            }
    ) {
        CompositionLocalProvider(LocalClothRefreshMotionController provides controller) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pageOffsetDp = if (playfulRefreshEnabled && motion.animationsEnabled) {
                            refreshPageOffsetDp(
                                phase = controller.phase,
                                pullDistanceDp = controller.pullDistancePx / density,
                                heldDistanceDp = controller.heldDistancePx / density,
                                releaseKind = controller.releaseKind,
                                releaseProgress = controller.releaseProgress.value
                            )
                        } else {
                            0f
                        }
                        translationY = pageOffsetDp * this.density
                    }
            ) {
                content()
            }

            if (playfulRefreshEnabled && motion.animationsEnabled && controller.phase != RefreshPhase.Idle) {
                HandClothRefreshArtwork(controller = controller)
            }

            if (showLegacyIndicator) {
                ElasticRefreshIndicator(
                    modifier = Modifier.align(Alignment.TopCenter),
                    tetherLength = 0.dp,
                    indicatorCenterY = 0.dp,
                    isRefreshing = isRefreshing || controller.phase == RefreshPhase.Refreshing,
                    isRequestPending = controller.refreshRequestPending,
                    rotationDegrees = 0f,
                    completionRippleProgress = 1f,
                    showButton = true,
                    controller = controller
                )
            }

            if (!motion.animationsEnabled && (isRefreshing || controller.phase == RefreshPhase.Refreshing)) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                        .size(RefreshIndicatorIconSize),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (failureVisible) {
                RefreshFailureBanner(
                    message = failureText,
                    onRetry = {
                        beginRefresh(0f, latestOnRetry.value)
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp)
                        .padding(top = RefreshErrorBannerTop)
                        .zIndex(2f)
                )
            }
        }
    }
}

@Composable
internal fun RefreshStaggeredItem(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val controller = LocalClothRefreshMotionController.current
    Box(
        modifier = modifier.graphicsLayer {
            if (controller != null) {
                translationY = refreshChildStaggerOffsetDp(
                    phase = controller.phase,
                    releaseKind = controller.releaseKind,
                    releaseProgress = controller.releaseProgress.value,
                    index = index
                ) * density
            }
        }
    ) {
        content()
    }
}

@Composable
private fun RefreshFailureBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.refresh_retry))
            }
        }
    }
}

@Composable
private fun ElasticRefreshIndicator(
    modifier: Modifier = Modifier,
    tetherLength: Dp,
    indicatorCenterY: Dp,
    isRefreshing: Boolean,
    isRequestPending: Boolean,
    rotationDegrees: Float,
    completionRippleProgress: Float,
    showButton: Boolean,
    controller: ClothRefreshMotionController? = null
) {
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val tetherPath = remember { Path() }
    val overlayHeight = RefreshAnimationOverlayHeight
    val pullThresholdPx = with(density) { RefreshThreshold.toPx() }
    val radiusPx = with(density) { RefreshIndicatorRadius.toPx() }
    val restingCenterPx = with(density) { RefreshIndicatorRestingOffset.toPx() }
    val iconDescription = stringResource(
        if (isRefreshing || isRequestPending) R.string.refreshing else R.string.pull_to_refresh
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(overlayHeight)
            .clipToBounds()
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerX = size.width / 2f
            val activePhase = controller?.phase
            val pullingDistancePx = controller?.pullDistancePx ?: 0f
            val tetherRequestedPx = if (activePhase == RefreshPhase.Pulling) {
                pullingDistancePx
            } else {
                controller?.tetherRecoil?.value ?: with(density) { tetherLength.toPx() }
            }
            val centerY = if (activePhase == RefreshPhase.Pulling) {
                radiusPx + pullingDistancePx
            } else {
                controller?.indicatorPosition?.value ?: with(density) { indicatorCenterY.toPx() }
            }
            val activeRotationDegrees = controller?.iconRotation?.value ?: rotationDegrees
            val activeRippleProgress = controller?.completionRipple?.value ?: completionRippleProgress
            val activeRefreshing = isRefreshing || activePhase == RefreshPhase.Refreshing
            val tetherEndY = min(
                tetherRequestedPx,
                (centerY - radiusPx).coerceAtLeast(0f)
            )
            val stretchProgress = (tetherRequestedPx / pullThresholdPx).coerceIn(0f, 1f)
            val radius = radiusPx
            val glowWidth = with(density) { 9.dp.toPx() }
            val tetherTopHalfWidth = with(density) { 25.dp.toPx() }
            val waistHalfWidth = with(density) {
                14.dp.toPx() * (1f - stretchProgress) + 4.dp.toPx() * stretchProgress
            }

            if (tetherEndY > 0.5f) {
                val neckY = tetherEndY * 0.58f
                tetherPath.reset()
                tetherPath.moveTo(centerX - tetherTopHalfWidth, -glowWidth)
                tetherPath.cubicTo(
                    centerX - tetherTopHalfWidth,
                    tetherEndY * 0.22f,
                    centerX - waistHalfWidth,
                    neckY * 0.48f,
                    centerX - waistHalfWidth,
                    neckY
                )
                tetherPath.cubicTo(
                    centerX - waistHalfWidth,
                    neckY + (tetherEndY - neckY) * 0.55f,
                    centerX - radius * 0.72f,
                    tetherEndY * 0.9f,
                    centerX - radius,
                    tetherEndY
                )
                tetherPath.lineTo(centerX + radius, tetherEndY)
                tetherPath.cubicTo(
                    centerX + radius * 0.72f,
                    tetherEndY * 0.9f,
                    centerX + waistHalfWidth,
                    neckY + (tetherEndY - neckY) * 0.55f,
                    centerX + waistHalfWidth,
                    neckY
                )
                tetherPath.cubicTo(
                    centerX + waistHalfWidth,
                    neckY * 0.48f,
                    centerX + tetherTopHalfWidth,
                    tetherEndY * 0.22f,
                    centerX + tetherTopHalfWidth,
                    -glowWidth
                )
                tetherPath.close()

                drawPath(
                    path = tetherPath,
                    color = colors.primary.copy(alpha = 0.12f + stretchProgress * 0.18f),
                    style = Stroke(width = glowWidth, cap = StrokeCap.Round)
                )
                drawPath(
                    path = tetherPath,
                    color = colors.primaryContainer.copy(alpha = 0.92f)
                )
                drawPath(
                    path = tetherPath,
                    color = colors.primary.copy(alpha = 0.12f + stretchProgress * 0.2f),
                    style = Stroke(width = with(density) { 1.dp.toPx() })
                )
            }

            if (showButton) {
                val center = Offset(centerX, centerY)
                drawCircle(
                    color = colors.primary.copy(alpha = 0.12f + stretchProgress * 0.16f),
                    radius = radius + with(density) { 7.dp.toPx() },
                    center = center
                )
                drawCircle(
                    color = colors.primaryContainer,
                    radius = radius,
                    center = center
                )
                drawCircle(
                    color = colors.outline.copy(alpha = 0.22f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = with(density) { 1.dp.toPx() })
                )

                if (activeRefreshing) {
                    val arcRadius = radius + with(density) { 3.dp.toPx() }
                    val arcSize = arcRadius * 2f
                    drawArc(
                        color = colors.primary.copy(alpha = 0.18f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(centerX - arcRadius, centerY - arcRadius),
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = with(density) { 2.dp.toPx() })
                    )
                    drawArc(
                        color = colors.primary,
                        startAngle = activeRotationDegrees - 90f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(centerX - arcRadius, centerY - arcRadius),
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = with(density) { 2.dp.toPx() }, cap = StrokeCap.Round)
                    )
                }
            }

            if (activeRippleProgress < 1f) {
                val progress = activeRippleProgress.coerceIn(0f, 1f)
                val rippleRadius = radius + with(density) { 6.dp.toPx() } +
                    with(density) { 17.dp.toPx() } * progress
                drawCircle(
                    color = colors.primary.copy(alpha = (1f - progress) * 0.22f),
                    radius = rippleRadius,
                    center = Offset(centerX, restingCenterPx),
                    style = Stroke(width = with(density) { 1.5.dp.toPx() })
                )
            }
        }

        if (showButton) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = iconDescription,
                tint = colors.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(RefreshIndicatorIconSize)
                    .graphicsLayer {
                        val iconCenterY = if (controller?.phase == RefreshPhase.Pulling) {
                            with(density) { RefreshIndicatorRadius.toPx() } +
                                controller.pullDistancePx
                        } else {
                            controller?.indicatorPosition?.value
                                ?: with(density) { indicatorCenterY.toPx() }
                        }
                        translationY = iconCenterY - with(density) {
                            RefreshIndicatorIconSize.toPx() / 2f
                        }
                        rotationZ = controller?.iconRotation?.value ?: rotationDegrees
                    }
            )
        }
    }
}

private enum class RefreshPreviewState {
    Idle,
    Pulling,
    Refreshing
}

@Composable
private fun ElasticRefreshPreview(
    themeMode: String,
    previewState: RefreshPreviewState
) {
    val isPulling = previewState == RefreshPreviewState.Pulling
    val isRefreshing = previewState == RefreshPreviewState.Refreshing
    val pullDistance = if (isPulling) RefreshThreshold * 0.72f else 0.dp
    val centerY = when {
        isPulling -> RefreshIndicatorRadius + pullDistance
        isRefreshing -> RefreshIndicatorRestingOffset
        else -> 0.dp
    }

    GebetaBirrTheme(themeMode = themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.accounts_and_wallets),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 24.dp)
                    )
                    repeat(5) { index ->
                        key(index) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(88.dp),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f)
                            ) {
                                Spacer(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
                if (previewState != RefreshPreviewState.Idle) {
                    ElasticRefreshIndicator(
                        modifier = Modifier.align(Alignment.TopCenter),
                        tetherLength = pullDistance,
                        indicatorCenterY = centerY,
                        isRefreshing = isRefreshing,
                        isRequestPending = false,
                        rotationDegrees = if (isRefreshing) 142f else 0f,
                        completionRippleProgress = 1f,
                        showButton = true
                    )
                }
            }
        }
    }
}

@Preview(name = "Light · Refresh idle", showBackground = true, widthDp = 390, heightDp = 700)
@Composable
private fun ElasticRefreshLightIdlePreview() {
    ElasticRefreshPreview(themeMode = "light", previewState = RefreshPreviewState.Idle)
}

@Preview(name = "Dark · Refresh idle", showBackground = true, widthDp = 390, heightDp = 700)
@Composable
private fun ElasticRefreshDarkIdlePreview() {
    ElasticRefreshPreview(themeMode = "dark", previewState = RefreshPreviewState.Idle)
}

@Preview(name = "Light · Mid pull", showBackground = true, widthDp = 390, heightDp = 700)
@Composable
private fun ElasticRefreshLightPullingPreview() {
    ElasticRefreshPreview(themeMode = "light", previewState = RefreshPreviewState.Pulling)
}

@Preview(name = "Dark · Mid pull", showBackground = true, widthDp = 390, heightDp = 700)
@Composable
private fun ElasticRefreshDarkPullingPreview() {
    ElasticRefreshPreview(themeMode = "dark", previewState = RefreshPreviewState.Pulling)
}

@Preview(name = "Light · Refreshing", showBackground = true, widthDp = 390, heightDp = 700)
@Composable
private fun ElasticRefreshLightRefreshingPreview() {
    ElasticRefreshPreview(themeMode = "light", previewState = RefreshPreviewState.Refreshing)
}

@Preview(name = "Dark · Refreshing", showBackground = true, widthDp = 390, heightDp = 700)
@Composable
private fun ElasticRefreshDarkRefreshingPreview() {
    ElasticRefreshPreview(themeMode = "dark", previewState = RefreshPreviewState.Refreshing)
}
