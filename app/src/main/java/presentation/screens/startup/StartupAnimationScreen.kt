package com.gebetabirr.ethiopia.presentation.screens.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.components.GebetaMarkBadge
import kotlinx.coroutines.delay

private const val SPLASH_VISIBLE_DURATION_MS = 1_080L
private const val SPLASH_MARK_REVEAL_DURATION_MS = 560
private const val SPLASH_EXIT_DURATION_MS = 240

/** A short, polished brand animation for app launch. */
@Composable
fun StartupAnimationScreen(onFinished: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val onFinishedState by rememberUpdatedState(onFinished)
    val revealProgress = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    val progress = revealProgress.value.coerceIn(0f, 1f)
    val contentAlpha = exitAlpha.value
    val titleReveal = ((progress - 0.16f) / 0.84f).coerceIn(0f, 1f)
    val taglineReveal = ((progress - 0.5f) / 0.5f).coerceIn(0f, 1f)

    val orbitTransition = rememberInfiniteTransition(label = "startup-orbit")
    val orbitRotation by orbitTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "startup-orbit-rotation"
    )
    val haloPulse by orbitTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "startup-halo-pulse"
    )

    LaunchedEffect(Unit) {
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 300f)
        )
        delay(SPLASH_VISIBLE_DURATION_MS - SPLASH_MARK_REVEAL_DURATION_MS.toLong())
        exitAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = SPLASH_EXIT_DURATION_MS, easing = FastOutSlowInEasing)
        )
        onFinishedState()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = contentAlpha }
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colorScheme.primaryContainer,
                        colorScheme.background,
                        colorScheme.secondaryContainer
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = colorScheme.primary.copy(alpha = 0.035f),
                radius = size.maxDimension * 0.34f,
                center = Offset(size.width * 0.88f, size.height * 0.29f)
            )
            drawCircle(
                color = colorScheme.secondary.copy(alpha = 0.035f),
                radius = size.maxDimension * 0.25f,
                center = Offset(size.width * 0.12f, size.height * 0.75f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(232.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val orbitRadius = size.minDimension * 0.43f
                    val innerRadius = size.minDimension * 0.33f
                    val pulseRadius = orbitRadius + 3.dp.toPx() + 5.dp.toPx() * haloPulse

                    drawCircle(
                        color = colorScheme.primary.copy(alpha = (1f - haloPulse) * 0.12f),
                        radius = pulseRadius,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawCircle(
                        color = colorScheme.outline.copy(alpha = 0.16f),
                        radius = orbitRadius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(
                        color = colorScheme.outline.copy(alpha = 0.12f),
                        radius = innerRadius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                colorScheme.primary.copy(alpha = 0.04f),
                                colorScheme.primary,
                                colorScheme.secondary,
                                colorScheme.primary.copy(alpha = 0.04f)
                            ),
                            center = center
                        ),
                        startAngle = orbitRotation - 90f,
                        sweepAngle = 104f,
                        useCenter = false,
                        topLeft = Offset(center.x - orbitRadius, center.y - orbitRadius),
                        size = Size(orbitRadius * 2f, orbitRadius * 2f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                    rotate(orbitRotation, pivot = center) {
                        drawCircle(
                            color = colorScheme.secondary,
                            radius = 4.dp.toPx(),
                            center = Offset(center.x, center.y - orbitRadius)
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .size(132.dp)
                        .graphicsLayer {
                            val scale = 0.84f + progress * 0.16f
                            scaleX = scale
                            scaleY = scale
                            translationY = (1f - progress) * 14.dp.toPx()
                            alpha = progress
                        },
                    shape = CircleShape,
                    color = colorScheme.surface.copy(alpha = 0.9f),
                    border = BorderStroke(
                        1.dp,
                        colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    tonalElevation = 3.dp,
                    shadowElevation = 12.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(110.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primaryContainer.copy(alpha = 0.52f))
                        )
                        GebetaMarkBadge(size = 86.dp, cornerRadius = 27.dp)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.app_name),
                color = colorScheme.onBackground,
                fontSize = 29.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = titleReveal
                    translationY = (1f - titleReveal) * 12.dp.toPx()
                }
            )
            Spacer(Modifier.height(9.dp))
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(colorScheme.primary, colorScheme.secondary)
                        )
                    )
                    .graphicsLayer {
                        alpha = titleReveal
                        scaleX = 0.65f + titleReveal * 0.35f
                    }
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.startup_tagline),
                color = colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .graphicsLayer {
                        alpha = taglineReveal
                        translationY = (1f - taglineReveal) * 8.dp.toPx()
                    }
            )
        }
    }
}
