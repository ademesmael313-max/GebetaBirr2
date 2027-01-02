package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

private val HandSkinBase = Color(0xFFE7A071)
private val HandSkinHighlight = Color(0xFFFFD0A3)
private val HandSkinShadow = Color(0xFF995434)

/** Original, resolution-independent hand and cloth artwork; the Canvas is intentionally decorative. */
@Composable
internal fun HandClothRefreshArtwork(
    controller: ClothRefreshMotionController,
    modifier: Modifier = Modifier
) {
    val theme = MaterialTheme.colorScheme
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
    ) {
        val phase = controller.phase
        if (phase == RefreshPhase.Idle) return@Canvas

        val pullDp = controller.pullDistancePx / density
        val heldDp = controller.heldDistancePx / density
        val releaseProgress = controller.releaseProgress.value.coerceIn(0f, 1f)
        val pageOffsetDp = refreshPageOffsetDp(
            phase = phase,
            pullDistanceDp = pullDp,
            heldDistanceDp = heldDp,
            releaseKind = controller.releaseKind,
            releaseProgress = releaseProgress
        )
        val pageY = pageOffsetDp * density
        if (pageY <= 1f) return@Canvas

        val cycle = controller.loadingCycle.value.coerceIn(0f, 1f)
        val grab = controller.grabProgress.value.coerceIn(0f, 1f)
        val swayDp = if (phase == RefreshPhase.Refreshing) loadingHandSwayDp(cycle) else 0f
        val loadingTilt = if (phase == RefreshPhase.Refreshing) loadingHandTiltDegrees(cycle) else 0f
        val grabDipDp = if (phase == RefreshPhase.Grabbing) {
            REFRESH_GRAB_DIP_DP * sin(PI.toFloat() * grab)
        } else {
            0f
        }
        val handLiftDp = when {
            phase == RefreshPhase.Releasing && controller.releaseKind == RefreshReleaseKind.Success ->
                successHandLiftDp(heldDp, releaseProgress)
            phase == RefreshPhase.Releasing && controller.releaseKind == RefreshReleaseKind.Failure ->
                -REFRESH_FAILURE_HAND_LIFT_DP * easeOutCubic(releaseProgress)
            else -> 0f
        }
        val contactY = pageY - 2.dp.toPx() + (handLiftDp + grabDipDp) * density
        val centerX = size.width / 2f + swayDp * density
        val handTilt = when (phase) {
            RefreshPhase.Refreshing -> loadingTilt
            RefreshPhase.Grabbing -> loadingTilt * (1f - grab)
            RefreshPhase.Releasing -> if (controller.releaseKind == RefreshReleaseKind.Failure) {
                REFRESH_FAILURE_HAND_TILT_DEGREES * (1f - releaseProgress)
            } else {
                0f
            }
            else -> 0f
        }
        val palmTopY = contactY - 70.dp.toPx()
        val wristY = palmTopY + 7.dp.toPx()

        if (phase == RefreshPhase.Releasing && controller.releaseKind == RefreshReleaseKind.Success) {
            drawFabricFoldFan(
                centerX = centerX,
                pinchY = contactY - 7.dp.toPx(),
                gapBottom = pageY,
                expansion = clothFoldExpansion(releaseProgress),
                colors = theme
            )
        }

        drawHandShadow(centerX = centerX, pageY = pageY, colors = theme)
        rotate(degrees = handTilt, pivot = Offset(centerX, wristY)) {
            drawForearm(centerX, wristY, theme)
            when (phase) {
                RefreshPhase.Pulling -> drawHandPose(
                    HandPose.Open,
                    centerX,
                    palmTopY,
                    contactY,
                    1f,
                    theme
                )
                RefreshPhase.Refreshing -> {
                    val relaxation = loadingFingerRelaxation(cycle)
                    drawHandPose(HandPose.Open, centerX, palmTopY, contactY, 1f - relaxation, theme)
                    drawHandPose(HandPose.HalfClosed, centerX, palmTopY, contactY, relaxation, theme)
                }
                RefreshPhase.Grabbing -> {
                    val openWeight = (1f - grab / 0.35f).coerceIn(0f, 1f)
                    val fistWeight = ((grab - 0.42f) / 0.58f).coerceIn(0f, 1f)
                    val halfWeight = (1f - openWeight - fistWeight).coerceIn(0f, 1f)
                    drawHandPose(HandPose.Open, centerX, palmTopY, contactY, openWeight, theme)
                    drawHandPose(HandPose.HalfClosed, centerX, palmTopY, contactY, halfWeight, theme)
                    drawHandPose(HandPose.Fist, centerX, palmTopY, contactY, fistWeight, theme)
                    drawPinchCreases(centerX, contactY, grab, theme)
                }
                RefreshPhase.Releasing -> when (controller.releaseKind) {
                    RefreshReleaseKind.Success -> {
                        val fistOpacity = (1f - releaseProgress / 0.32f).coerceIn(0f, 1f)
                        if (fistOpacity > 0f) {
                            drawHandPose(
                                HandPose.Fist,
                                centerX,
                                palmTopY,
                                contactY,
                                fistOpacity,
                                theme
                            )
                        }
                    }
                    RefreshReleaseKind.Failure -> {
                        val progress = easeOutCubic(releaseProgress)
                        drawHandPose(HandPose.HalfClosed, centerX, palmTopY, contactY, 1f - progress, theme)
                        drawHandPose(HandPose.Open, centerX, palmTopY, contactY, progress, theme)
                    }
                    RefreshReleaseKind.SnapBack -> {
                        val openWeight = releaseProgress
                        drawHandPose(HandPose.HalfClosed, centerX, palmTopY, contactY, 1f - openWeight, theme)
                        drawHandPose(HandPose.Open, centerX, palmTopY, contactY, openWeight, theme)
                    }
                }
                RefreshPhase.Idle -> Unit
            }
        }
    }
}

private enum class HandPose {
    Open,
    HalfClosed,
    Fist
}

private fun DrawScope.drawHandShadow(centerX: Float, pageY: Float, colors: androidx.compose.material3.ColorScheme) {
    val shadowWidth = 98.dp.toPx()
    val shadowHeight = 22.dp.toPx()
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                colors.onSurface.copy(alpha = 0.24f),
                colors.onSurface.copy(alpha = 0.11f),
                Color.Transparent
            ),
            center = Offset(centerX, pageY - 1.dp.toPx()),
            radius = shadowWidth * 0.62f
        ),
        topLeft = Offset(centerX - shadowWidth / 2f, pageY - shadowHeight / 2f),
        size = Size(shadowWidth, shadowHeight)
    )
}

private fun DrawScope.drawForearm(
    centerX: Float,
    wristY: Float,
    colors: androidx.compose.material3.ColorScheme
) {
    val armHalfWidth = 17.dp.toPx()
    val wristHalfWidth = 15.dp.toPx()
    val top = -22.dp.toPx()
    val path = Path().apply {
        moveTo(centerX - armHalfWidth, top)
        cubicTo(
            centerX - armHalfWidth - 2.dp.toPx(),
            top + 42.dp.toPx(),
            centerX - wristHalfWidth - 2.dp.toPx(),
            wristY - 18.dp.toPx(),
            centerX - wristHalfWidth,
            wristY
        )
        lineTo(centerX + wristHalfWidth, wristY)
        cubicTo(
            centerX + wristHalfWidth + 2.dp.toPx(),
            wristY - 18.dp.toPx(),
            centerX + armHalfWidth + 2.dp.toPx(),
            top + 42.dp.toPx(),
            centerX + armHalfWidth,
            top
        )
        close()
    }
    drawPath(path, brush = skinBrush(top, wristY), alpha = 0.98f)
    drawPath(
        path = path,
        color = colors.onSurface.copy(alpha = 0.12f),
        style = Stroke(width = 0.8.dp.toPx())
    )
    drawLine(
        color = HandSkinHighlight.copy(alpha = 0.62f),
        start = Offset(centerX - 9.dp.toPx(), top + 8.dp.toPx()),
        end = Offset(centerX - 10.dp.toPx(), wristY - 7.dp.toPx()),
        strokeWidth = 2.dp.toPx()
    )
}

private fun DrawScope.drawHandPose(
    pose: HandPose,
    centerX: Float,
    palmTopY: Float,
    contactY: Float,
    alpha: Float,
    colors: androidx.compose.material3.ColorScheme
) {
    if (alpha <= 0.01f) return
    val palmBottomY = contactY - 21.dp.toPx()
    val palm = Path().apply {
        moveTo(centerX - 15.dp.toPx(), palmTopY + 2.dp.toPx())
        cubicTo(
            centerX - 29.dp.toPx(), palmTopY + 11.dp.toPx(),
            centerX - 27.dp.toPx(), palmBottomY - 8.dp.toPx(),
            centerX - 22.dp.toPx(), palmBottomY
        )
        cubicTo(
            centerX - 10.dp.toPx(), palmBottomY + 10.dp.toPx(),
            centerX + 13.dp.toPx(), palmBottomY + 8.dp.toPx(),
            centerX + 23.dp.toPx(), palmBottomY - 2.dp.toPx()
        )
        cubicTo(
            centerX + 29.dp.toPx(), palmBottomY - 17.dp.toPx(),
            centerX + 24.dp.toPx(), palmTopY + 9.dp.toPx(),
            centerX + 14.dp.toPx(), palmTopY + 2.dp.toPx()
        )
        close()
    }
    drawPath(path = palm, brush = skinBrush(palmTopY, contactY), alpha = alpha)
    drawPath(
        path = palm,
        color = colors.onSurface.copy(alpha = 0.15f * alpha),
        style = Stroke(width = 0.9.dp.toPx())
    )

    when (pose) {
        HandPose.Open -> drawOpenFingers(centerX, palmTopY, contactY, alpha, colors)
        HandPose.HalfClosed -> drawHalfClosedFingers(centerX, palmTopY, contactY, alpha, colors)
        HandPose.Fist -> drawFist(centerX, palmTopY, contactY, alpha, colors)
    }

    // A quiet palm crease keeps the cartoon readable without adding noisy detail.
    drawLine(
        color = HandSkinShadow.copy(alpha = 0.32f * alpha),
        start = Offset(centerX - 11.dp.toPx(), palmTopY + 31.dp.toPx()),
        end = Offset(centerX + 10.dp.toPx(), palmTopY + 35.dp.toPx()),
        strokeWidth = 1.2.dp.toPx()
    )
    drawLine(
        color = HandSkinHighlight.copy(alpha = 0.66f * alpha),
        start = Offset(centerX - 17.dp.toPx(), palmTopY + 18.dp.toPx()),
        end = Offset(centerX - 10.dp.toPx(), palmTopY + 14.dp.toPx()),
        strokeWidth = 1.2.dp.toPx()
    )
}

private fun DrawScope.drawOpenFingers(
    centerX: Float,
    palmTopY: Float,
    contactY: Float,
    alpha: Float,
    colors: androidx.compose.material3.ColorScheme
) {
    val widths = listOf(9.5f, 10.5f, 10.5f, 9.5f)
    val heights = listOf(32f, 40f, 43f, 35f)
    val offsets = listOf(-18f, -6f, 6f, 18f)
    widths.indices.forEach { index ->
        val width = widths[index].dp.toPx()
        val height = heights[index].dp.toPx()
        val x = centerX + offsets[index].dp.toPx() - width / 2f
        val y = contactY - height
        drawRoundRect(
            brush = skinBrush(y, contactY),
            topLeft = Offset(x, y),
            size = Size(width, height + 2.dp.toPx()),
            cornerRadius = CornerRadius(width / 2f),
            alpha = alpha
        )
        drawRoundRect(
            color = colors.onSurface.copy(alpha = 0.13f * alpha),
            topLeft = Offset(x, y),
            size = Size(width, height + 2.dp.toPx()),
            cornerRadius = CornerRadius(width / 2f),
            style = Stroke(width = 0.8.dp.toPx())
        )
        drawLine(
            color = HandSkinShadow.copy(alpha = 0.25f * alpha),
            start = Offset(x + width * 0.22f, y + height * 0.48f),
            end = Offset(x + width * 0.78f, y + height * 0.48f),
            strokeWidth = 0.8.dp.toPx()
        )
    }
    drawThumb(centerX, palmTopY, contactY, alpha, colors, isFist = false)
}

private fun DrawScope.drawHalfClosedFingers(
    centerX: Float,
    palmTopY: Float,
    contactY: Float,
    alpha: Float,
    colors: androidx.compose.material3.ColorScheme
) {
    val fingerY = contactY - 44.dp.toPx()
    val fingerHeight = 22.dp.toPx()
    val fingerWidth = 11.dp.toPx()
    listOf(-17f, -5.5f, 5.5f, 17f).forEachIndexed { index, xOffset ->
        val x = centerX + xOffset.dp.toPx() - fingerWidth / 2f
        val y = fingerY + if (index % 2 == 0) 2.dp.toPx() else 0f
        drawRoundRect(
            brush = skinBrush(y, y + fingerHeight),
            topLeft = Offset(x, y),
            size = Size(fingerWidth, fingerHeight),
            cornerRadius = CornerRadius(fingerWidth / 2f),
            alpha = alpha
        )
        drawRoundRect(
            color = colors.onSurface.copy(alpha = 0.15f * alpha),
            topLeft = Offset(x, y),
            size = Size(fingerWidth, fingerHeight),
            cornerRadius = CornerRadius(fingerWidth / 2f),
            style = Stroke(width = 0.8.dp.toPx())
        )
        drawLine(
            color = HandSkinShadow.copy(alpha = 0.28f * alpha),
            start = Offset(x + 2.dp.toPx(), y + fingerHeight * 0.55f),
            end = Offset(x + fingerWidth - 2.dp.toPx(), y + fingerHeight * 0.55f),
            strokeWidth = 0.8.dp.toPx()
        )
    }
    drawThumb(centerX, palmTopY, contactY, alpha, colors, isFist = false)
}

private fun DrawScope.drawFist(
    centerX: Float,
    palmTopY: Float,
    contactY: Float,
    alpha: Float,
    colors: androidx.compose.material3.ColorScheme
) {
    val fistTop = contactY - 54.dp.toPx()
    val fistWidth = 49.dp.toPx()
    val fistHeight = 48.dp.toPx()
    drawRoundRect(
        brush = skinBrush(fistTop, contactY),
        topLeft = Offset(centerX - fistWidth / 2f, fistTop),
        size = Size(fistWidth, fistHeight),
        cornerRadius = CornerRadius(17.dp.toPx()),
        alpha = alpha
    )
    drawRoundRect(
        color = colors.onSurface.copy(alpha = 0.15f * alpha),
        topLeft = Offset(centerX - fistWidth / 2f, fistTop),
        size = Size(fistWidth, fistHeight),
        cornerRadius = CornerRadius(17.dp.toPx()),
        style = Stroke(width = 0.9.dp.toPx())
    )
    listOf(-16f, -5f, 6f, 17f).forEach { offset ->
        val knuckleWidth = 10.dp.toPx()
        drawRoundRect(
            brush = skinBrush(fistTop, fistTop + 20.dp.toPx()),
            topLeft = Offset(centerX + offset.dp.toPx() - knuckleWidth / 2f, fistTop + 1.dp.toPx()),
            size = Size(knuckleWidth, 19.dp.toPx()),
            cornerRadius = CornerRadius(knuckleWidth / 2f),
            alpha = alpha
        )
        drawLine(
            color = HandSkinShadow.copy(alpha = 0.32f * alpha),
            start = Offset(centerX + offset.dp.toPx() - 3.dp.toPx(), fistTop + 14.dp.toPx()),
            end = Offset(centerX + offset.dp.toPx() + 3.dp.toPx(), fistTop + 14.dp.toPx()),
            strokeWidth = 0.8.dp.toPx()
        )
    }
    drawThumb(centerX, palmTopY, contactY, alpha, colors, isFist = true)
}

private fun DrawScope.drawThumb(
    centerX: Float,
    palmTopY: Float,
    contactY: Float,
    alpha: Float,
    colors: androidx.compose.material3.ColorScheme,
    isFist: Boolean
) {
    val path = Path().apply {
        if (isFist) {
            moveTo(centerX + 20.dp.toPx(), contactY - 44.dp.toPx())
            cubicTo(
                centerX + 34.dp.toPx(), contactY - 41.dp.toPx(),
                centerX + 32.dp.toPx(), contactY - 24.dp.toPx(),
                centerX + 21.dp.toPx(), contactY - 20.dp.toPx()
            )
            cubicTo(
                centerX + 12.dp.toPx(), contactY - 19.dp.toPx(),
                centerX + 7.dp.toPx(), contactY - 28.dp.toPx(),
                centerX + 10.dp.toPx(), contactY - 36.dp.toPx()
            )
        } else {
            moveTo(centerX + 17.dp.toPx(), palmTopY + 24.dp.toPx())
            cubicTo(
                centerX + 31.dp.toPx(), palmTopY + 27.dp.toPx(),
                centerX + 31.dp.toPx(), palmTopY + 42.dp.toPx(),
                centerX + 21.dp.toPx(), palmTopY + 46.dp.toPx()
            )
            cubicTo(
                centerX + 13.dp.toPx(), palmTopY + 46.dp.toPx(),
                centerX + 9.dp.toPx(), palmTopY + 38.dp.toPx(),
                centerX + 11.dp.toPx(), palmTopY + 31.dp.toPx()
            )
        }
        close()
    }
    drawPath(path, brush = skinBrush(palmTopY, contactY), alpha = alpha)
    drawPath(
        path = path,
        color = colors.onSurface.copy(alpha = 0.15f * alpha),
        style = Stroke(width = 0.8.dp.toPx())
    )
}

private fun DrawScope.drawPinchCreases(
    centerX: Float,
    contactY: Float,
    progress: Float,
    colors: androidx.compose.material3.ColorScheme
) {
    val alpha = (progress * 0.72f).coerceIn(0f, 0.72f)
    if (alpha <= 0.01f) return
    listOf(-1f, 1f).forEach { side ->
        val crease = Path().apply {
            moveTo(centerX + side * 24.dp.toPx(), contactY - 27.dp.toPx())
            cubicTo(
                centerX + side * 37.dp.toPx(), contactY - 19.dp.toPx(),
                centerX + side * 39.dp.toPx(), contactY - 6.dp.toPx(),
                centerX + side * 29.dp.toPx(), contactY + 1.dp.toPx()
            )
        }
        drawPath(
            path = crease,
            color = colors.onSurface.copy(alpha = alpha),
            style = Stroke(width = 1.1.dp.toPx())
        )
    }
    drawLine(
        color = colors.onSurface.copy(alpha = alpha * 0.7f),
        start = Offset(centerX - 8.dp.toPx(), contactY - 11.dp.toPx()),
        end = Offset(centerX + 7.dp.toPx(), contactY - 11.dp.toPx()),
        strokeWidth = 1.dp.toPx()
    )
}

private fun DrawScope.drawFabricFoldFan(
    centerX: Float,
    pinchY: Float,
    gapBottom: Float,
    expansion: Float,
    colors: androidx.compose.material3.ColorScheme
) {
    val reveal = expansion.coerceIn(0f, 1f)
    if (reveal <= 0.015f || gapBottom <= 1f) return
    val start = Offset(centerX, pinchY.coerceIn(0f, gapBottom))
    val width = size.width
    val rays = listOf(
        Offset(0f, gapBottom * 0.42f),
        Offset(width * 0.08f, gapBottom),
        Offset(width * 0.25f, gapBottom * 0.96f),
        Offset(width * 0.43f, gapBottom),
        Offset(width * 0.58f, gapBottom),
        Offset(width * 0.76f, gapBottom * 0.96f),
        Offset(width * 0.92f, gapBottom),
        Offset(width, gapBottom * 0.42f)
    )
    val alpha = (0.86f * reveal).coerceIn(0f, 0.86f)
    val lift = 0.06f * gapBottom * (1f - reveal)

    rays.zipWithNext().forEachIndexed { index, (rawEndA, rawEndB) ->
        val endA = Offset(
            x = start.x + (rawEndA.x - start.x) * reveal,
            y = start.y + (rawEndA.y - start.y) * reveal
        )
        val endB = Offset(
            x = start.x + (rawEndB.x - start.x) * reveal,
            y = start.y + (rawEndB.y - start.y) * reveal
        )
        val middleX = (endA.x + endB.x) / 2f
        val path = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(
                start.x + (endA.x - start.x) * 0.32f + lift * 0.12f,
                start.y + (endA.y - start.y) * 0.43f,
                endA.x - width * 0.025f * reveal,
                endA.y - gapBottom * 0.12f * reveal,
                endA.x,
                endA.y
            )
            lineTo(endB.x, endB.y)
            cubicTo(
                endB.x - width * 0.025f * reveal,
                endB.y - gapBottom * 0.12f * reveal,
                start.x + (endB.x - start.x) * 0.32f - lift * 0.12f,
                start.y + (endB.y - start.y) * 0.43f,
                start.x,
                start.y
            )
            close()
        }
        val shade = if (index % 2 == 0) {
            colors.onSurface.copy(alpha = 0.24f * alpha)
        } else {
            colors.outline.copy(alpha = 0.2f * alpha)
        }
        val highlight = if (index % 2 == 0) {
            colors.surface.copy(alpha = 0.36f * alpha)
        } else {
            colors.surfaceVariant.copy(alpha = 0.31f * alpha)
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(shade, colors.surfaceVariant.copy(alpha = 0.08f * alpha), highlight),
                start = start,
                end = Offset(middleX, (endA.y + endB.y) / 2f)
            )
        )
        val ridge = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(
                start.x + (middleX - start.x) * 0.33f,
                start.y + gapBottom * 0.2f,
                middleX,
                gapBottom * 0.73f,
                middleX,
                (endA.y + endB.y) / 2f
            )
        }
        drawPath(
            path = ridge,
            color = if (index % 2 == 0) shade.copy(alpha = shade.alpha * 0.85f) else highlight,
            style = Stroke(width = (1.4.dp.toPx() * reveal).coerceAtLeast(0.5.dp.toPx()))
        )
    }
}

private fun skinBrush(startY: Float, endY: Float): Brush = Brush.linearGradient(
    colors = listOf(HandSkinHighlight, HandSkinBase, HandSkinShadow.copy(alpha = 0.9f)),
    start = Offset(0f, startY),
    end = Offset(0f, max(startY + 1f, endY))
)
