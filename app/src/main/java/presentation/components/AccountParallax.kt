package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs

/** Signed page distance from the pager snap position, normalized to the adjacent-page range. */
@OptIn(ExperimentalFoundationApi::class)
fun PagerState.pageOffsetFor(page: Int): Float =
    ((currentPage - page) + currentPageOffsetFraction).coerceIn(-1f, 1f)

/** Applies a horizontal parallax shift relative to the card's measured width. */
fun Modifier.accountParallaxX(
    pageOffset: Float,
    cardWidthPx: Float,
    shiftFraction: Float,
    motionEnabled: Boolean
): Modifier = graphicsLayer {
    translationX = if (motionEnabled) {
        pageOffset.coerceIn(-1f, 1f) * cardWidthPx * shiftFraction
    } else {
        0f
    }
}

/** Scales and softens neighboring cards while keeping the centered page full-sized. */
fun Modifier.accountPageDepth(
    pageOffset: Float,
    motionEnabled: Boolean,
    cameraDistancePx: Float
): Modifier = graphicsLayer {
    val offset = if (motionEnabled) pageOffset.coerceIn(-1f, 1f) else 0f
    val centeredFraction = 1f - abs(offset)
    val pageScale = 0.94f + centeredFraction * 0.06f

    scaleX = pageScale
    scaleY = pageScale
    alpha = 0.82f + centeredFraction * 0.18f
    rotationY = -offset * 5f
    cameraDistance = cameraDistancePx
}
