package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
    val progress = remember(itemKey) { Animatable(0f) }

    LaunchedEffect(itemKey) {
        kotlinx.coroutines.delay(index.coerceIn(0, maxDelayItems) * 24L)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        )
    }

    val fraction = progress.value
    return graphicsLayer {
        alpha = fraction
        translationY = (1f - fraction) * 10.dp.toPx()
        val scale = 0.985f + fraction * 0.015f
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

    LaunchedEffect(key, isSelected) {
        if (isSelected) {
            scale.snapTo(0.82f)
            scale.animateTo(
                targetValue = 1.1f,
                animationSpec = spring(dampingRatio = 0.64f, stiffness = 520f)
            )
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 700f)
            )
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

    LaunchedEffect(key, isSelected) {
        if (isSelected) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
            )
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
