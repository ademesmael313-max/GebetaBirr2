package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry

/**
 * A firm's tile: its monogram on its own brand colour.
 *
 * The firms' real artwork is trademarked and cannot be bundled, so each firm is identified by a
 * two-to-three letter mark in its brand colour rather than an approximated logo. The tile keeps a
 * white-on-colour or dark-on-light contrast automatically, chosen from the colour's luminance.
 */
@Composable
fun FirmLogo(
    firmCode: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
    /** Optional one-shot scale pop, e.g. when a card first appears. */
    popScale: Float = 1f
) {
    val firm = PropFirmRegistry.fromCode(firmCode)
    val brand = runCatching { Color(android.graphics.Color.parseColor(firm?.brandColorHex)) }
        .getOrDefault(MaterialTheme.colorScheme.primary)
    val monogram = firm?.monogram?.takeIf { it.isNotBlank() }
        ?: firmCode.take(2).uppercase()
    val onBrand = if (brand.luminance() > 0.55f) Color(0xFF101418) else Color.White
    val shape = RoundedCornerShape(size * 0.3f)

    Box(
        modifier = modifier
            .size(size)
            .scale(popScale)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(brand, brand.copy(alpha = 0.82f)),
                    start = Offset.Zero,
                    end = Offset.Infinite
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // A faint inner ring gives the flat colour some depth without another asset.
        Canvas(Modifier.fillMaxSize()) {
            drawRoundRect(
                color = onBrand.copy(alpha = 0.16f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                    size.toPx() * 0.3f,
                    size.toPx() * 0.3f
                ),
                style = Stroke(width = size.toPx() * 0.05f)
            )
        }
        Text(
            text = monogram,
            color = onBrand,
            fontWeight = FontWeight.Black,
            fontSize = monogramFontSize(monogram, size),
            maxLines = 1
        )
    }
}

/** Brand monogram with a short fade-and-rise entrance for ranked and recent-item lists. */
@Composable
fun GebetaFirmMonogramTile(
    firmCode: String,
    staggerIndex: Int = 0,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val delayMillis = (staggerIndex.coerceAtLeast(0) * 36).coerceAtMost(300)
    val entrance = remember(firmCode, staggerIndex) { Animatable(0f) }
    LaunchedEffect(firmCode, staggerIndex) {
        entrance.snapTo(0f)
        kotlinx.coroutines.delay(delayMillis.toLong())
        entrance.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        )
    }
    val entranceProgress = entrance.value
    FirmLogo(
        firmCode = firmCode,
        size = size,
        modifier = modifier
            .alpha(entranceProgress)
            .offset(y = 10.dp * (1f - entranceProgress))
            .scale(0.96f + 0.04f * entranceProgress)
    )
}

/** A 1.6x FTMO needs a smaller font than a 2-letter mark to fit the same tile. */
private fun monogramFontSize(monogram: String, size: Dp): TextUnit {
    val scale = when {
        monogram.length >= 4 -> 0.26f
        monogram.length == 3 -> 0.32f
        else -> 0.4f
    }
    return (size.value * scale).sp
}

/** Relative luminance, used to pick a readable monogram colour. */
private fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue

/**
 * A one-shot entrance for a dashboard card: it fades and rises into place.
 *
 * Kept as an explicit scale/alpha rather than an animation library so every card starts from a
 * known state and nothing is left mid-animation when the list recycles.
 */
@Composable
fun rememberEntrance(index: Int): Pair<Float, Float> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // Stagger by position so the column assembles top-down instead of all at once.
        kotlinx.coroutines.delay((index.coerceAtMost(6)) * 55L)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        )
    }
    val alpha: Float = progress.value
    val scale: Float = 0.94f + 0.06f * progress.value
    return alpha to scale
}

/**
 * An amount that counts up to its value when it first appears.
 *
 * A big net number that arrives still is easy to skim past; counting to it makes the drop from
 * "I am up" to "I am down" register. Starts from zero and lands exactly on [target].
 */
@Composable
fun rememberCountUp(target: Double, durationMillis: Int = 900): Double {
    // Animated as a 0..1 progress and scaled by the target: Float precision is ample for a
    // dollar figure at display size, and it avoids a second animation vector type.
    val progress = remember(target) { Animatable(0f) }
    LaunchedEffect(target) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)
        )
    }
    return target * progress.value
}

/**
 * A soft pulsing halo. Used on the one thing on the screen that is time-sensitive: a payout
 * window that is open right now.
 */
@Composable
fun PulsingHalo(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp
) {
    val transition = rememberInfiniteTransition(label = "halo")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo-pulse"
    )

    Box(modifier = modifier.size(size * 2.4f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size * 2.4f * pulse)
                .clip(RoundedCornerShape(percent = 50))
                .background(color.copy(alpha = 0.22f * (1f - pulse * 0.4f)))
        )
        Box(
            Modifier
                .size(size)
                .clip(RoundedCornerShape(percent = 50))
                .background(color)
        )
    }
}

/** A bar that grows from zero to [fraction] instead of appearing already full. */
@Composable
fun rememberGrowFraction(fraction: Float, delayMillis: Int = 0): Float {
    val animatable = remember(fraction) { Animatable(0f) }
    LaunchedEffect(fraction) {
        if (delayMillis > 0) kotlinx.coroutines.delay(delayMillis.toLong())
        animatable.animateTo(
            targetValue = fraction.coerceIn(0f, 1f),
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f)
        )
    }
    return animatable.value
}
