package com.gebetabirr.ethiopia.presentation.screens.qibla

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Colour tokens for the Qibla compass. The dial sits on an emerald "night sky" in dark mode and on
 * a soft ivory surface in light mode, with a single warm-gold accent reserved for the Kaaba needle.
 */
@Immutable
internal data class QiblaCompassPalette(
    val isDark: Boolean,
    val heroTop: Color,
    val heroBottom: Color,
    val heroBorder: Color,
    val heroText: Color,
    val heroMuted: Color,
    val dialCenter: Color,
    val dialEdge: Color,
    val dialRing: Color,
    val tickMajor: Color,
    val tickMinor: Color,
    val labelMuted: Color,
    val gold: Color,
    val goldBright: Color,
    val hubFill: Color,
    val hubBorder: Color,
    val glow: Color,
    val kaabaBody: Color,
)

@Composable
internal fun qiblaCompassPalette(): QiblaCompassPalette {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.4f
    val gold = scheme.secondary
    return if (isDark) {
        QiblaCompassPalette(
            isDark = true,
            heroTop = Color(0xFF0C2A20),
            heroBottom = Color(0xFF07150F),
            heroBorder = Color(0xFF2C6A52),
            heroText = Color(0xFFF1F7F2),
            heroMuted = Color(0xFFA9C2B4),
            dialCenter = Color(0xFF123C2D),
            dialEdge = Color(0xFF081E15),
            dialRing = Color(0xFF2F6D55),
            tickMajor = Color(0xFFEAF4ED),
            tickMinor = Color(0xFF8FAEA0),
            labelMuted = Color(0xFF9BB8A9),
            gold = gold,
            goldBright = Color(0xFFFFD54F),
            hubFill = Color(0xFF0E3125),
            hubBorder = Color(0xFF3B7C62),
            glow = Color(0xFFFFD54F),
            kaabaBody = Color(0xFF101512)
        )
    } else {
        QiblaCompassPalette(
            isDark = false,
            heroTop = Color(0xFFF1F8F3),
            heroBottom = Color(0xFFDDEDE3),
            heroBorder = Color(0xFFB9D6C6),
            heroText = Color(0xFF10231A),
            heroMuted = Color(0xFF4F6A5C),
            dialCenter = Color(0xFFFFFFFF),
            dialEdge = Color(0xFFE4F0E7),
            dialRing = Color(0xFFBFD8CB),
            tickMajor = Color(0xFF1E3A2C),
            tickMinor = Color(0xFF9BB3A6),
            labelMuted = Color(0xFF6F887A),
            gold = gold,
            goldBright = Color(0xFFC88A2B),
            hubFill = Color(0xFFFFFFFF),
            hubBorder = Color(0xFFCBE0D4),
            glow = Color(0xFFC88A2B),
            kaabaBody = Color(0xFF1B211D)
        )
    }
}

private val CardinalLabels = listOf(
    0f to "N",
    45f to "NE",
    90f to "E",
    135f to "SE",
    180f to "S",
    225f to "SW",
    270f to "W",
    315f to "NW"
)

/**
 * Compass dial that points at the Kaaba.
 *
 * The bezel rotates with the device heading while the gold needle stays locked on the Qibla, so a
 * correctly oriented phone shows the needle straight up under the gold marker at 12 o'clock.
 *
 * @param headingDegrees true (declination corrected) heading of the phone, or null when the compass
 *   sensor is unavailable.
 * @param qiblaBearingDegrees absolute bearing of the Kaaba, in degrees clockwise from true north.
 * @param isAligned true when the device is pointing within the alignment tolerance.
 * @param hubCaption localized label shown above the live heading inside the hub.
 */
@Composable
internal fun QiblaCompassDial(
    headingDegrees: Float?,
    qiblaBearingDegrees: Float,
    isAligned: Boolean,
    contentDescription: String,
    hubCaption: String,
    modifier: Modifier = Modifier,
) {
    val palette = qiblaCompassPalette()
    val animatedHeading = rememberCompassAngle(headingDegrees)
    val needleAngle = if (animatedHeading == null) {
        qiblaBearingDegrees
    } else {
        normalizeDegrees(qiblaBearingDegrees - animatedHeading)
    }
    val bezelRotation = -(animatedHeading ?: 0f)

    val pulse = rememberInfiniteTransition(label = "qibla-dial-pulse")
    val glowProgress by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "qibla-dial-glow"
    )
    val alignProgress by animateFloatAsState(
        targetValue = if (isAligned) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 260f),
        label = "qibla-align"
    )

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { this.contentDescription = contentDescription }
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outer = size.minDimension / 2f
        val radius = outer * 0.955f
        val minSide = size.minDimension

        // --- Ambient glow behind the dial ------------------------------------------------
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.glow.copy(alpha = 0.06f + 0.10f * alignProgress * glowProgress),
                    Color.Transparent
                ),
                center = center,
                radius = outer
            ),
            radius = outer,
            center = center
        )

        // --- Dial plate -----------------------------------------------------------------
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.dialCenter, palette.dialEdge),
                center = Offset(center.x, center.y - radius * 0.28f),
                radius = radius * 1.45f
            ),
            radius = radius,
            center = center
        )
        drawCircle(
            color = palette.goldBright.copy(alpha = 0.55f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawCircle(
            color = palette.dialRing.copy(alpha = 0.40f),
            radius = radius - 6.dp.toPx(),
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )

        // Khatam: two interlaced squares forming an eight-pointed star, the classic
        // geometric motif of Islamic art. It stays fixed to the face while the bezel turns.
        drawKhatamStar(
            center = center,
            radius = radius * 0.58f,
            color = palette.goldBright.copy(alpha = 0.16f + 0.12f * alignProgress),
            strokeColor = palette.goldBright.copy(alpha = 0.40f + 0.25f * alignProgress)
        )

        // --- Rotating bezel: ticks, cardinals, compass degrees --------------------------
        rotate(bezelRotation, pivot = center) {
            drawBeadRing(
                center = center,
                radius = radius - 3.dp.toPx(),
                color = palette.goldBright.copy(alpha = 0.6f)
            )
            drawCardinalRing(
                center = center,
                radius = radius,
                palette = palette
            )
        }

        // --- Fixed "where the phone points" marker at 12 o'clock ------------------------
        val markerTop = center.y - radius
        if (animatedHeading != null) {
            val markerHeight = 11.dp.toPx()
            val markerHalfWidth = 7.dp.toPx()
            val markerPath = Path().apply {
                moveTo(center.x, markerTop + markerHeight + 2.dp.toPx())
                lineTo(center.x - markerHalfWidth, markerTop + 2.dp.toPx())
                lineTo(center.x + markerHalfWidth, markerTop + 2.dp.toPx())
                close()
            }
            drawPath(
                path = markerPath,
                color = if (isAligned) palette.goldBright else palette.heroText.copy(alpha = 0.85f)
            )
        }

        // --- Qibla needle ---------------------------------------------------------------
        val needleLength = radius - 70.dp.toPx()
        val tip = polarOffset(center, needleAngle, needleLength)
        val baseHalfWidth = 4.5.dp.toPx()
        val tipHalfWidth = 1.4.dp.toPx()
        val perpendicular = Offset(cos(toRadians(needleAngle)), sin(toRadians(needleAngle)))

        val shaft = Path().apply {
            moveTo(center.x + perpendicular.x * baseHalfWidth, center.y + perpendicular.y * baseHalfWidth)
            lineTo(tip.x + perpendicular.x * tipHalfWidth, tip.y + perpendicular.y * tipHalfWidth)
            lineTo(tip.x, tip.y)
            lineTo(tip.x - perpendicular.x * tipHalfWidth, tip.y - perpendicular.y * tipHalfWidth)
            lineTo(center.x - perpendicular.x * baseHalfWidth, center.y - perpendicular.y * baseHalfWidth)
            close()
        }

        // Soft glow under the needle, stronger as the phone lines up.
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.glow.copy(alpha = 0f),
                    palette.glow.copy(alpha = 0.16f + 0.24f * alignProgress)
                ),
                start = center,
                end = tip
            ),
            start = center,
            end = tip,
            strokeWidth = (10.dp + 6.dp * alignProgress).toPx(),
            cap = StrokeCap.Round
        )
        drawPath(
            path = shaft,
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.gold.copy(alpha = 0.65f),
                    if (isAligned) palette.goldBright else palette.gold
                ),
                start = center,
                end = tip
            )
        )

        // Kaaba badge at the needle tip: a gold ring around the Kaaba itself.
        drawCircle(color = palette.glow.copy(alpha = 0.22f), radius = 11.5.dp.toPx(), center = tip)
        drawCircle(color = palette.goldBright, radius = 9.dp.toPx(), center = tip)
        drawKaabaGlyph(center = tip, palette = palette, cubeSize = 10.dp.toPx())

        // --- Centre hub with the live heading -------------------------------------------
        val hubRadius = (minSide * 0.14f).coerceIn(34.dp.toPx(), 48.dp.toPx())
        drawCircle(
            color = palette.glow.copy(alpha = 0.10f + 0.16f * alignProgress),
            radius = hubRadius + 6.dp.toPx(),
            center = center
        )
        drawCircle(color = palette.hubFill, radius = hubRadius, center = center)
        drawCircle(
            color = if (isAligned) palette.gold else palette.hubBorder,
            radius = hubRadius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )

        val headingValue = if (animatedHeading == null) null else normalizeDegrees(animatedHeading)
        val valueText = headingValue?.let { "${it.roundToInt() % 360}°" } ?: "—"
        drawCenteredLabel(
            text = valueText,
            x = center.x,
            baselineY = center.y + hubRadius * 0.22f,
            color = palette.heroText,
            textSizePx = hubRadius * 0.58f,
            bold = true
        )
        drawCenteredLabel(
            text = headingValue?.let { cardinalDirection(it) } ?: "",
            x = center.x,
            baselineY = center.y + hubRadius * 0.72f,
            color = if (isAligned) palette.gold else palette.heroMuted,
            textSizePx = hubRadius * 0.24f,
            bold = true
        )
        if (headingValue != null) {
            drawCenteredLabel(
                text = hubCaption,
                x = center.x,
                baselineY = center.y - hubRadius * 0.44f,
                color = palette.heroMuted.copy(alpha = 0.75f),
                textSizePx = hubRadius * 0.17f,
                bold = false
            )
        }

        // Alignment halo
        if (alignProgress > 0.01f) {
            drawCircle(
                color = palette.glow.copy(alpha = 0.14f * alignProgress),
                radius = radius + 4.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawKhatamStar(
    center: Offset,
    radius: Float,
    color: Color,
    strokeColor: Color,
) {
    val fill = Path()
    // Two squares, one rotated 45°, whose union outlines an eight-pointed star.
    for (offset in listOf(0f, 45f)) {
        val corners = List(4) { polarOffset(center, offset + it * 90f, radius) }
        val square = Path().apply {
            moveTo(corners[0].x, corners[0].y)
            lineTo(corners[1].x, corners[1].y)
            lineTo(corners[2].x, corners[2].y)
            lineTo(corners[3].x, corners[3].y)
            close()
        }
        fill.addPath(square)
        drawPath(path = square, color = strokeColor, style = Stroke(width = 1.dp.toPx()))
    }
    drawPath(path = fill, color = color)
    // A thin inner ring marks the star's core.
    val core = radius * 0.42f
    drawCircle(color = strokeColor, radius = core, center = center, style = Stroke(width = 1.dp.toPx()))
}

/** Evenly spaced gold beads, the kind of repeating ornament found on mosque domes and screens. */
private fun DrawScope.drawBeadRing(
    center: Offset,
    radius: Float,
    color: Color,
) {
    val beadRadius = 1.1.dp.toPx()
    for (index in 0 until 72) {
        drawCircle(
            color = color,
            radius = beadRadius,
            center = polarOffset(center, index * 5f, radius)
        )
    }
}

private fun DrawScope.drawCardinalRing(
    center: Offset,
    radius: Float,
    palette: QiblaCompassPalette,
) {
    val tickOuter = radius - 11.dp.toPx()
    for (index in 0 until 72) {
        val degrees = index * 5f
        val isMajor = index % 6 == 0
        val isMid = index % 2 == 0
        val length = when {
            isMajor -> 14.dp.toPx()
            isMid -> 8.dp.toPx()
            else -> 4.5.dp.toPx()
        }
        val start = polarOffset(center, degrees, tickOuter - length)
        val end = polarOffset(center, degrees, tickOuter)
        drawLine(
            color = when {
                isMajor -> palette.tickMajor.copy(alpha = 0.9f)
                isMid -> palette.tickMinor.copy(alpha = 0.7f)
                else -> palette.tickMinor.copy(alpha = 0.4f)
            },
            start = start,
            end = end,
            strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Cardinal letters sit inside the tick ring; north gets the gold treatment.
    CardinalLabels.forEach { (degrees, label) ->
        val isNorth = degrees == 0f
        val isOrdinal = label.length > 1
        val labelRadius = radius - 50.dp.toPx()
        val position = polarOffset(center, degrees, labelRadius)
        drawCenteredLabel(
            text = label,
            x = position.x,
            baselineY = position.y + if (isNorth) 0f else 1.dp.toPx(),
            color = when {
                isNorth -> palette.goldBright
                isOrdinal -> palette.labelMuted.copy(alpha = 0.85f)
                else -> palette.tickMajor
            },
            textSizePx = if (isNorth) {
                17.dp.toPx()
            } else if (isOrdinal) {
                8.5.dp.toPx()
            } else {
                13.dp.toPx()
            },
            bold = !isOrdinal
        )
    }

    // Degree labels every 30°, skipping the cardinal positions to keep the dial calm.
    for (step in 1 until 12) {
        val degrees = step * 30f
        if (degrees % 90f == 0f) continue
        val position = polarOffset(center, degrees, radius - 34.dp.toPx())
        drawCenteredLabel(
            text = degrees.roundToInt().toString(),
            x = position.x,
            baselineY = position.y + 1.dp.toPx(),
            color = palette.labelMuted.copy(alpha = 0.55f),
            textSizePx = 7.dp.toPx(),
            bold = false
        )
    }
}

private fun DrawScope.drawKaabaGlyph(
    center: Offset,
    palette: QiblaCompassPalette,
    cubeSize: Float,
) {
    val half = cubeSize / 2f
    val top = center.y - half
    val cubePath = Path().apply {
        moveTo(center.x - half, top)
        lineTo(center.x + half, top)
        lineTo(center.x + half, center.y + half)
        lineTo(center.x - half, center.y + half)
        close()
    }
    drawPath(cubePath, palette.kaabaBody)
    // The kiswah band sits in the upper third of the Kaaba, inset from the edge.
    drawRect(
        color = palette.gold,
        topLeft = Offset(center.x - half, top + cubeSize * 0.22f),
        size = Size(cubeSize, cubeSize * 0.16f)
    )
}

private fun DrawScope.drawCenteredLabel(
    text: String,
    x: Float,
    baselineY: Float,
    color: Color,
    textSizePx: Float,
    bold: Boolean,
) {
    if (text.isEmpty()) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        textAlign = Paint.Align.CENTER
        textSize = textSizePx
        typeface = Typeface.create(
            Typeface.DEFAULT,
            if (bold) Typeface.BOLD else Typeface.NORMAL
        )
    }
    drawContext.canvas.nativeCanvas.drawText(text, x, baselineY, paint)
}

private fun polarOffset(center: Offset, degrees: Float, distance: Float): Offset {
    val radians = toRadians(degrees)
    return Offset(
        center.x + (sin(radians) * distance),
        center.y - (cos(radians) * distance)
    )
}

private fun toRadians(degrees: Float): Float = (degrees * PI / 180.0).toFloat()

/**
 * Smoothly follows a target angle, always taking the shortest path across the 0°/360° seam.
 */
@Composable
internal fun rememberCompassAngle(targetAngle: Float?): Float? {
    val angle = remember { Animatable(0f) }
    val initialized = remember { booleanArrayOf(false) }
    LaunchedEffect(targetAngle) {
        if (targetAngle == null) return@LaunchedEffect
        if (!initialized[0]) {
            initialized[0] = true
            angle.snapTo(targetAngle)
            return@LaunchedEffect
        }
        angle.animateTo(
            targetValue = angle.value + shortestAngleDelta(angle.value, targetAngle),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 260f
            )
        )
    }
    return if (initialized[0]) angle.value else targetAngle
}

internal fun shortestAngleDelta(from: Float, to: Float): Float {
    val normalizedFrom = normalizeDegrees(from)
    val normalizedTo = normalizeDegrees(to)
    return ((normalizedTo - normalizedFrom + 540f) % 360f) - 180f
}

internal fun normalizeDegrees(degrees: Float): Float = ((degrees % 360f) + 360f) % 360f

internal fun cardinalDirection(degrees: Float): String {
    val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = ((normalizeDegrees(degrees) + 22.5f) / 45f).toInt() % directions.size
    return directions[index]
}
