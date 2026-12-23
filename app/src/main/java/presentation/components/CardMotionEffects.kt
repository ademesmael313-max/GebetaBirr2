package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.presentation.theme.defaultSpatial
import com.gebetabirr.ethiopia.presentation.theme.fastEffects
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial
import com.gebetabirr.ethiopia.presentation.theme.isGebetaMotionEnabled
import com.gebetabirr.ethiopia.presentation.theme.slowSpatial
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Small, one-shot rise-in for the first few rows of a freshly opened or filtered list. Capping the
 * delay keeps long histories responsive; stable item keys ensure scrolling does not restart it.
 */
@Composable
fun Modifier.staggeredEntrance(
    itemKey: Any,
    index: Int,
    maxDelayItems: Int = 6
): Modifier {
    val spatialProgress = remember(itemKey) { Animatable(0f) }
    val effectsProgress = remember(itemKey) { Animatable(0f) }
    val staggerDelayMillis = index.coerceIn(0, maxDelayItems) * 24L
    val motionEnabled = isGebetaMotionEnabled()
    val spatialSpec = fastSpatial<Float>()
    val effectsSpec = fastEffects<Float>()

    LaunchedEffect(itemKey, motionEnabled) {
        if (motionEnabled) delay(staggerDelayMillis)
        coroutineScope {
            launch { spatialProgress.animateTo(1f, animationSpec = spatialSpec) }
            launch { effectsProgress.animateTo(1f, animationSpec = effectsSpec) }
        }
    }

    val spatialFraction = spatialProgress.value
    val effectsFraction = effectsProgress.value
    return graphicsLayer {
        alpha = effectsFraction
        translationY = (1f - spatialFraction) * 10.dp.toPx()
        val scale = 0.985f + spatialFraction * 0.015f
        scaleX = scale
        scaleY = scale
    }
}

/** A one-shot logo pop each time a carousel card becomes the focused card. */
@Composable
fun rememberCardLogoBounce(
    key: Any,
    isSelected: Boolean
): Animatable<Float, AnimationVector1D> {
    val scale = remember(key) { Animatable(1f) }
    val motionEnabled = isGebetaMotionEnabled()
    val bounceSpec = fastSpatial<Float>()
    val settleSpec = defaultSpatial<Float>()

    LaunchedEffect(key, isSelected, motionEnabled) {
        if (isSelected && motionEnabled) {
            scale.snapTo(0.82f)
            scale.animateTo(targetValue = 1.1f, animationSpec = bounceSpec)
            scale.animateTo(targetValue = 1f, animationSpec = settleSpec)
        } else {
            scale.snapTo(1f)
        }
    }

    return scale
}

/** A brief highlight sweep that plays once when a bank or exchange card is selected. */
@Composable
fun CardSelectionSheen(
    key: Any,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val progress = remember(key) { Animatable(1f) }
    val motionEnabled = isGebetaMotionEnabled()
    val sheenSpec = slowSpatial<Float>()

    LaunchedEffect(key, isSelected, motionEnabled) {
        if (isSelected && motionEnabled) {
            progress.snapTo(0f)
            progress.animateTo(targetValue = 1f, animationSpec = sheenSpec)
        } else {
            progress.snapTo(1f)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val fraction = progress.value
        if (!isSelected || fraction >= 1f) return@Canvas

        val bandWidth = size.width * 0.22f
        val centerX = -bandWidth + fraction * (size.width + bandWidth * 2f)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.16f),
                    Color.Transparent
                ),
                start = Offset(centerX - bandWidth, 0f),
                end = Offset(centerX + bandWidth, size.height)
            )
        )
    }
}
