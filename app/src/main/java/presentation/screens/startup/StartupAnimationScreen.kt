package com.gebetabirr.ethiopia.presentation.screens.startup

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.presentation.components.BankLogoImage
import com.gebetabirr.ethiopia.presentation.components.GebetaMarkBadge
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val SPLASH_DURATION_MS = 1_850L
private const val SPLASH_EXIT_DURATION_MS = 300

/** A brief launch screen with every registered bank/wallet and crypto exchange in moving orbits. */
@Composable
fun StartupAnimationScreen(onFinished: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val onFinishedState by rememberUpdatedState(onFinished)
    var isExiting by remember { mutableStateOf(false) }
    val contentAlpha by animateFloatAsState(
        targetValue = if (isExiting) 0f else 1f,
        animationSpec = tween(SPLASH_EXIT_DURATION_MS),
        label = "startup-fade"
    )

    LaunchedEffect(Unit) {
        delay(SPLASH_DURATION_MS)
        isExiting = true
        delay(SPLASH_EXIT_DURATION_MS.toLong())
        onFinishedState()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = contentAlpha }
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.13f),
                        colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val availableHeight = (maxHeight - 124.dp).coerceAtLeast(220.dp)
        val orbitSize = minOf(maxWidth, availableHeight, 360.dp)
        val compact = orbitSize < 310.dp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            FinancialOrbit(
                size = orbitSize,
                compact = compact,
                modifier = Modifier.size(orbitSize)
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.app_name),
                color = colorScheme.onBackground,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.startup_tagline),
                color = colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(21.dp))
            LoadingDots(color = colorScheme.primary)
        }
    }
}

@Composable
private fun FinancialOrbit(
    size: Dp,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val bankItems = remember { BankRegistry.allBanks }
    val cryptoItems = remember { CryptoExchange.entries.toList() }
    val orbitTransition = rememberInfiniteTransition(label = "financial-orbits")
    val bankRotation by orbitTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8_500, easing = LinearEasing)
        ),
        label = "bank-orbit-rotation"
    )
    val cryptoRotation by orbitTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6_500, easing = LinearEasing)
        ),
        label = "crypto-orbit-rotation"
    )
    val brandPulse by orbitTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brand-pulse"
    )

    val bankRings = remember(bankItems, compact, size) {
        if (compact) {
            listOf(
                bankItems.filterIndexed { index, _ -> index % 2 == 0 } to (size / 2f - 15.dp),
                bankItems.filterIndexed { index, _ -> index % 2 != 0 } to (size * 0.30f)
            )
        } else {
            listOf(bankItems to (size / 2f - 18.dp))
        }
    }
    val cryptoRadius = if (compact) size * 0.17f else size * 0.28f
    val bankLogoSize = if (compact) 21.dp else 26.dp
    val cryptoBadgeSize = if (compact) 28.dp else 38.dp
    val centerMarkSize = if (compact) 44.dp else 78.dp

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        OrbitTracks(size = size, compact = compact, color = colorScheme.primary)

        bankRings.forEachIndexed { ringIndex, (ringItems, radius) ->
            val ringDirection = if (compact && ringIndex == 1) -0.72f else 1f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = bankRotation * ringDirection }
            ) {
                ringItems.forEachIndexed { index, bank ->
                    val angle = orbitAngle(index, ringItems.size)
                    BankLogoImage(
                        bankInfo = bank,
                        size = bankLogoSize,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(
                                x = radius * cos(angle.toDouble()).toFloat(),
                                y = radius * sin(angle.toDouble()).toFloat()
                            )
                            // Keep each logo upright while its position revolves around the center.
                            .graphicsLayer { rotationZ = -bankRotation * ringDirection }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = cryptoRotation }
        ) {
            cryptoItems.forEachIndexed { index, exchange ->
                val angle = orbitAngle(index, cryptoItems.size)
                CryptoOrbitBadge(
                    exchange = exchange,
                    size = cryptoBadgeSize,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(
                            x = cryptoRadius * cos(angle.toDouble()).toFloat(),
                            y = cryptoRadius * sin(angle.toDouble()).toFloat()
                        )
                        .graphicsLayer { rotationZ = -cryptoRotation }
                )
            }
        }

        Box(
            modifier = Modifier
                .size(if (compact) 68.dp else 112.dp)
                .clip(CircleShape)
                .background(colorScheme.primary.copy(alpha = 0.09f)),
            contentAlignment = Alignment.Center
        ) {
            GebetaMarkBadge(
                size = centerMarkSize,
                cornerRadius = if (compact) 16.dp else 27.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = brandPulse
                    scaleY = brandPulse
                }
            )
        }
    }
}

@Composable
private fun OrbitTracks(size: Dp, compact: Boolean, color: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val outerRadius = this.size.minDimension / 2f - 11.dp.toPx()
        val line = Stroke(
            width = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 7.dp.toPx()))
        )
        val trackColor = color.copy(alpha = 0.18f)

        drawCircle(
            color = trackColor,
            radius = outerRadius,
            center = center,
            style = line
        )
        if (compact) {
            drawCircle(
                color = trackColor.copy(alpha = 0.8f),
                radius = size.toPx() * 0.30f,
                center = center,
                style = line
            )
            drawCircle(
                color = trackColor.copy(alpha = 0.65f),
                radius = size.toPx() * 0.17f,
                center = center,
                style = line
            )
        } else {
            drawCircle(
                color = trackColor.copy(alpha = 0.8f),
                radius = size.toPx() * 0.28f,
                center = center,
                style = line
            )
        }
    }
}

@Composable
private fun CryptoOrbitBadge(
    exchange: CryptoExchange,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val (mark, brandColor) = when (exchange) {
        CryptoExchange.BINANCE -> "B" to Color(0xFFF0B90B)
        CryptoExchange.COINBASE -> "C" to Color(0xFF1652F0)
        CryptoExchange.KRAKEN -> "K" to Color(0xFF5741D9)
        CryptoExchange.BYBIT -> "BY" to Color(0xFFF7A600)
        CryptoExchange.OKX -> "OKX" to Color(0xFF151515)
    }
    val markSize = if (mark.length > 1) 10.sp else 16.sp

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.dp, brandColor.copy(alpha = 0.5f), CircleShape)
            .semantics { contentDescription = exchange.displayName },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = mark,
            color = brandColor,
            fontSize = markSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp
        )
    }
}

@Composable
private fun LoadingDots(color: Color) {
    val transition = rememberInfiniteTransition(label = "startup-loading-dots")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 540, delayMillis = index * 150),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "loading-dot-$index"
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alpha))
            )
        }
    }
}

private fun orbitAngle(index: Int, count: Int): Float =
    (2.0 * PI * index / count - PI / 2.0).toFloat()
