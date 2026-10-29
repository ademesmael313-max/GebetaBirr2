package com.gebetabirr.ethiopia.presentation.screens.startup

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.components.GebetaMarkBadge
import kotlinx.coroutines.delay

private const val SPLASH_DURATION_MS = 1_050L
private const val SPLASH_EXIT_DURATION_MS = 220

/** A quiet brand reveal for a faster, less distracting app launch. */
@Composable
fun StartupAnimationScreen(onFinished: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val onFinishedState by rememberUpdatedState(onFinished)
    var hasStarted by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }

    val revealProgress by animateFloatAsState(
        targetValue = if (hasStarted) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "startup-mark-reveal"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (isExiting) 0f else 1f,
        animationSpec = tween(durationMillis = SPLASH_EXIT_DURATION_MS),
        label = "startup-exit-fade"
    )
    val titleReveal = ((revealProgress - 0.18f) / 0.82f).coerceIn(0f, 1f)
    val taglineReveal = ((revealProgress - 0.48f) / 0.52f).coerceIn(0f, 1f)

    LaunchedEffect(Unit) {
        hasStarted = true
        delay(SPLASH_DURATION_MS)
        isExiting = true
        delay(SPLASH_EXIT_DURATION_MS.toLong())
        onFinishedState()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = contentAlpha }
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.11f),
                        colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(modifier = Modifier.size(148.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(colorScheme.primary.copy(alpha = 0.055f))
                )
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary.copy(alpha = 0.07f))
                )
                GebetaMarkBadge(
                    size = 88.dp,
                    cornerRadius = 26.dp,
                    modifier = Modifier.graphicsLayer {
                        val scale = 0.9f + revealProgress * 0.1f
                        scaleX = scale
                        scaleY = scale
                        translationY = (1f - revealProgress) * 14.dp.toPx()
                        alpha = revealProgress
                    }
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = stringResource(R.string.app_name),
                color = colorScheme.onBackground,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = titleReveal
                    translationY = (1f - titleReveal) * 9.dp.toPx()
                }
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(colorScheme.primary, colorScheme.secondary)
                        )
                    )
                    .graphicsLayer {
                        alpha = titleReveal
                        scaleX = titleReveal
                    }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.startup_tagline),
                color = colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = taglineReveal
                    translationY = (1f - taglineReveal) * 7.dp.toPx()
                }
            )
        }
    }
}
