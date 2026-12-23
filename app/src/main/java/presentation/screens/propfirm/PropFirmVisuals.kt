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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.PropFirmInfo
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

/**
 * Reusable prop-firm logo tile. A licensed, identifiable asset is shown when available;
 * every other registered or unknown firm gets a high-contrast monogram fallback.
 */
@Composable
fun GebetaPropFirmLogo(
    firmCode: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
    staggerIndex: Int = 0,
    popScale: Float = 1f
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
    val progress = entrance.value
    val firm = PropFirmRegistry.fromCode(firmCode)
    val firmName = stringResource(PropFirmRegistry.displayNameResId(firmCode))
    val logoResId = PropFirmRegistry.logoResIdForFirmId(firmCode)
    val description = stringResource(
        if (logoResId != null) {
            R.string.prop_firm_logo_content_description
        } else {
            R.string.prop_firm_monogram_content_description
        },
        firmName
    )

    PropFirmLogoSurface(
        firm = firm,
        firmCode = firmCode,
        logoResId = logoResId,
        contentDescription = description,
        size = size,
        modifier = modifier
            .alpha(progress)
            .offset(y = 10.dp * (1f - progress))
            .scale(popScale * (0.96f + 0.04f * progress))
    )
}

@Composable
private fun PropFirmLogoSurface(
    firm: PropFirmInfo?,
    firmCode: String,
    logoResId: Int?,
    contentDescription: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val brandColor = firm?.brandColorHex?.toGebetaColor()
        ?: MaterialTheme.colorScheme.primary
    val logoBackground = firm?.logoBackgroundColorHex?.toGebetaColor()
        ?: MaterialTheme.colorScheme.surfaceVariant
    val fallbackMonogram = firmCode.trim().take(2).uppercase()
    val monogram = firm?.monogram?.takeIf(String::isNotBlank)
        ?: if (fallbackMonogram.isNotBlank()) {
            fallbackMonogram
        } else {
            stringResource(R.string.prop_firm_unknown_monogram)
        }
    val onBrand = if (brandColor.luminance() > 0.55f) Color(0xFF101418) else Color.White
    val shape = RoundedCornerShape(size * 0.3f)
    val tileModifier = modifier
        .size(size)
        .clip(shape)
        .background(if (logoResId != null) logoBackground else brandColor)
        .clearAndSetSemantics { this.contentDescription = contentDescription }

    Box(modifier = tileModifier, contentAlignment = Alignment.Center) {
        if (logoResId != null) {
            Image(
                painter = painterResource(logoResId),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(size * 0.08f)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(brandColor, brandColor.copy(alpha = 0.82f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = monogram,
                    color = onBrand,
                    fontWeight = FontWeight.Black,
                    fontSize = monogramFontSize(monogram, size),
                    maxLines = 1
                )
            }
        }
    }
}

private fun String.toGebetaColor(): Color = runCatching {
    Color(android.graphics.Color.parseColor(this))
}.getOrDefault(Color(0xFF5E6A75))

@Preview(name = "Firm tile · light", showBackground = true)
@Composable
private fun PropFirmTileLightPreview() {
    GebetaBirrTheme(themeMode = "light") {
        Surface(
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            GebetaPropFirmLogo(firmCode = "FUNDEDNEXT", size = 56.dp)
        }
    }
}

@Preview(
    name = "Firm tile · dark",
    showBackground = true,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun PropFirmTileDarkPreview() {
    GebetaBirrTheme(themeMode = "dark") {
        Surface(
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            GebetaPropFirmLogo(firmCode = "FUNDEDNEXT", size = 56.dp)
        }
    }
}

@Preview(name = "Firm monogram fallback · light", showBackground = true)
@Composable
private fun PropFirmMonogramLightPreview() {
    GebetaBirrTheme(themeMode = "light") {
        Surface(
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            GebetaPropFirmLogo(firmCode = "FUNDINGPIPS_ULTRA", size = 56.dp)
        }
    }
}

@Preview(
    name = "Firm monogram fallback · dark",
    showBackground = true,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun PropFirmMonogramDarkPreview() {
    GebetaBirrTheme(themeMode = "dark") {
        Surface(
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            GebetaPropFirmLogo(firmCode = "FUNDINGPIPS_ULTRA", size = 56.dp)
        }
    }
}

private fun monogramFontSize(monogram: String, size: Dp): TextUnit {
    val scale = when {
        monogram.length >= 4 -> 0.26f
        monogram.length == 3 -> 0.32f
        else -> 0.4f
    }
    return (size.value * scale).sp
}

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
