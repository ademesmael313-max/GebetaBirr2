package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

private val RefreshThreshold = 96.dp
private val MaxPullMultiplier = 1.65f
private val RefreshIndicatorRadius = 19.dp
private val RefreshIndicatorRestingOffset = 52.dp
private val RefreshIndicatorIconSize = 22.dp
private val RefreshDragResistance = 0.76f
private val RefreshAnimationOverlayHeight = 232.dp

/**
 * A nested-scroll pull-to-refresh container with an elastic tether and spring-driven refresh
 * indicator. The child content owns scrolling; this wrapper only consumes downward overscroll at
 * the top and gives upward scrolls back to the child after the tether has recoiled.
 */
@Composable
fun GebetaElasticRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { RefreshThreshold.toPx() }
    val maxPullPx = thresholdPx * MaxPullMultiplier
    val indicatorRadiusPx = with(density) { RefreshIndicatorRadius.toPx() }
    val restingOffsetPx = with(density) { RefreshIndicatorRestingOffset.toPx() }
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestEnabled = rememberUpdatedState(enabled)
    val latestIsRefreshing = rememberUpdatedState(isRefreshing)
    val latestOnRefresh = rememberUpdatedState(onRefresh)

    var pullDistancePx by remember { mutableFloatStateOf(0f) }
    var isPulling by remember { mutableStateOf(false) }
    var thresholdHapticPlayed by remember { mutableStateOf(false) }
    var refreshRequestPending by remember { mutableStateOf(false) }
    var hasObservedRefresh by remember { mutableStateOf(isRefreshing) }

    val tetherRecoil = remember { Animatable(0f) }
    val indicatorPosition = remember { Animatable(0f) }
    val iconRotation = remember { Animatable(0f) }
    val completionRipple = remember { Animatable(1f) }

    LaunchedEffect(isRefreshing, restingOffsetPx) {
        if (isRefreshing) {
            hasObservedRefresh = true
            val positionAlreadyLaunching = refreshRequestPending
            refreshRequestPending = true
            coroutineScope {
                launch {
                    if (!positionAlreadyLaunching) {
                        indicatorPosition.animateTo(
                            targetValue = restingOffsetPx,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f)
                        )
                    }
                }
                launch {
                    while (true) {
                        iconRotation.animateTo(
                            targetValue = 360f,
                            animationSpec = tween(durationMillis = 900, easing = LinearEasing)
                        )
                        iconRotation.snapTo(0f)
                    }
                }
            }
        } else if (hasObservedRefresh) {
            hasObservedRefresh = false
            coroutineScope {
                launch {
                    val angle = iconRotation.value % 360f
                    val nearestZero = if (angle <= 180f) {
                        iconRotation.value - angle
                    } else {
                        iconRotation.value + (360f - angle)
                    }
                    iconRotation.animateTo(
                        targetValue = nearestZero,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
                    )
                    iconRotation.snapTo(0f)
                }
                launch {
                    completionRipple.snapTo(0f)
                    completionRipple.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    indicatorPosition.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 520f)
                    )
                }
            }
            refreshRequestPending = false
        }
    }

    LaunchedEffect(enabled, isRefreshing) {
        if (!enabled && !isRefreshing) {
            pullDistancePx = 0f
            isPulling = false
            thresholdHapticPlayed = false
            refreshRequestPending = false
            coroutineScope {
                launch {
                    tetherRecoil.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 520f)
                    )
                }
                launch {
                    indicatorPosition.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 520f)
                    )
                }
            }
        }
    }

    suspend fun finishPull(): Boolean {
        if (!isPulling || pullDistancePx <= 0f) return false

        val releasedDistance = pullDistancePx
        val shouldRefresh = latestEnabled.value &&
            !latestIsRefreshing.value &&
            !refreshRequestPending &&
            releasedDistance >= thresholdPx

        pullDistancePx = 0f
        isPulling = false
        thresholdHapticPlayed = false
        tetherRecoil.snapTo(releasedDistance)
        indicatorPosition.snapTo(indicatorRadiusPx + releasedDistance)

        if (shouldRefresh) {
            refreshRequestPending = true
        }

        scope.launch {
            coroutineScope {
                launch {
                    tetherRecoil.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 400f)
                    )
                }
                launch {
                    indicatorPosition.animateTo(
                        targetValue = if (shouldRefresh) restingOffsetPx else 0f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 400f)
                    )
                }
            }

            if (shouldRefresh) {
                delay(900)
                if (!latestIsRefreshing.value && refreshRequestPending) {
                    refreshRequestPending = false
                    indicatorPosition.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 520f)
                    )
                }
            }
        }
        if (shouldRefresh) latestOnRefresh.value.invoke()
        return true
    }

    val nestedScrollConnection = remember(
        thresholdPx,
        maxPullPx,
        indicatorRadiusPx,
        restingOffsetPx
    ) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (
                    available.y >= 0f ||
                    abs(available.x) > abs(available.y) ||
                    pullDistancePx <= 0f
                ) {
                    return Offset.Zero
                }

                val rawUpwardDistance = -available.y
                val consumedDistance = min(rawUpwardDistance, pullDistancePx / RefreshDragResistance)
                pullDistancePx = (pullDistancePx - consumedDistance * RefreshDragResistance)
                    .coerceAtLeast(0f)
                if (pullDistancePx == 0f) {
                    isPulling = false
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
                    available.y <= 0f ||
                    abs(available.x) > abs(available.y) ||
                    !latestEnabled.value ||
                    latestIsRefreshing.value ||
                    refreshRequestPending
                ) {
                    return Offset.Zero
                }

                if (!isPulling) {
                    isPulling = true
                    thresholdHapticPlayed = false
                }
                val previousDistance = pullDistancePx
                pullDistancePx = (pullDistancePx + available.y * RefreshDragResistance)
                    .coerceAtMost(maxPullPx)
                if (
                    !thresholdHapticPlayed &&
                    previousDistance < thresholdPx &&
                    pullDistancePx >= thresholdPx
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

    val displayedTetherPx = if (isPulling) pullDistancePx else tetherRecoil.value
    val displayedCenterPx = if (isPulling) {
        indicatorRadiusPx + pullDistancePx
    } else {
        indicatorPosition.value
    }
    val showButton = isPulling || isRefreshing || refreshRequestPending ||
        displayedCenterPx > indicatorRadiusPx * 0.65f
    val showIndicator = showButton || displayedTetherPx > 0.5f || completionRipple.value < 1f

    Box(
        modifier = modifier.nestedScroll(nestedScrollConnection)
    ) {
        content()

        if (showIndicator) {
            ElasticRefreshIndicator(
                modifier = Modifier.align(Alignment.TopCenter),
                tetherLength = with(density) { displayedTetherPx.toDp() },
                indicatorCenterY = with(density) { displayedCenterPx.toDp() },
                isRefreshing = isRefreshing,
                isRequestPending = refreshRequestPending,
                rotationDegrees = iconRotation.value,
                completionRippleProgress = completionRipple.value,
                showButton = showButton
            )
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
    showButton: Boolean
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
            val centerY = with(density) { indicatorCenterY.toPx() }
            val tetherRequestedPx = with(density) { tetherLength.toPx() }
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

                if (isRefreshing) {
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
                        startAngle = rotationDegrees - 90f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(centerX - arcRadius, centerY - arcRadius),
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = with(density) { 2.dp.toPx() }, cap = StrokeCap.Round)
                    )
                }
            }

            if (completionRippleProgress < 1f) {
                val progress = completionRippleProgress.coerceIn(0f, 1f)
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
                    .offset(y = indicatorCenterY - RefreshIndicatorIconSize / 2f)
                    .size(RefreshIndicatorIconSize)
                    .graphicsLayer { rotationZ = rotationDegrees }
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
