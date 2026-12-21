package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Voice capture toggle with a compact idle pill and an expanded live-listening capsule. */
@Composable
fun GebetaVoiceWaveformButton(
    isListening: Boolean,
    amplitude: Float,
    isAvailable: Boolean,
    onToggleListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hapticFeedback = LocalHapticFeedback.current
    var previousListening by remember { mutableStateOf(isListening) }
    LaunchedEffect(isListening) {
        if (previousListening != isListening) {
            hapticFeedback.performHapticFeedback(
                if (isListening) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
            )
            previousListening = isListening
        }
    }

    val buttonWidth by animateDpAsState(
        targetValue = if (isListening) 196.dp else 88.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "voice-button-capsule-width"
    )
    val actionDescription = stringResource(
        when {
            !isAvailable -> R.string.voice_unavailable_button
            isListening -> R.string.voice_stop_listening
            else -> R.string.voice_start_listening
        }
    )
    val containerColor = if (isListening) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = if (isListening) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        onClick = onToggleListening,
        enabled = isAvailable,
        modifier = modifier
            .width(buttonWidth)
            .height(52.dp)
            .semantics { contentDescription = actionDescription },
        shape = RoundedCornerShape(26.dp),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = if (isAvailable) 5.dp else 0.dp
    ) {
        AnimatedContent(
            targetState = isListening,
            contentAlignment = Alignment.Center,
            transitionSpec = {
                fadeIn(tween(90)) togetherWith fadeOut(tween(75))
            },
            label = "voice-button-waveform-content"
        ) { listening ->
            if (listening) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    GebetaVoiceWaveform(
                        isListening = true,
                        amplitude = amplitude,
                        modifier = Modifier.width(58.dp).height(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.voice_listening),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            } else if (isAvailable) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    GebetaVoiceWaveform(
                        isListening = false,
                        amplitude = 0f,
                        modifier = Modifier.width(28.dp).height(20.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/** Five idle breathing bars expand to seven microphone-driven bars while listening. */
@Composable
fun GebetaVoiceWaveform(
    isListening: Boolean,
    amplitude: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voice-waveform-idle")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 960, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "voice-waveform-phase"
    )
    val breathing by infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 860, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice-waveform-breath"
    )
    val smoothAmplitude by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 320f),
        label = "voice-waveform-amplitude"
    )
    val barColor = MaterialTheme.colorScheme.primary

    Canvas(modifier = modifier) {
        val count = if (isListening) 7 else 5
        val gap = if (isListening) 3.dp.toPx() else 2.dp.toPx()
        val barWidth = (size.width - gap * (count - 1)).coerceAtLeast(0f) / count
        val phaseRadians = phase * 2.0 * PI
        for (index in 0 until count) {
            val wave = abs(sin(phaseRadians + index * 0.78)).toFloat()
            val energy = when {
                !isListening -> breathing
                smoothAmplitude < 0.035f -> breathing
                else -> smoothAmplitude
            }
            val normalizedHeight = (0.18f + energy * (0.50f + 0.32f * wave)).coerceIn(0.16f, 1f)
            val barHeight = size.height * normalizedHeight
            val left = index * (barWidth + gap)
            val top = (size.height - barHeight) / 2f
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Preview(showBackground = true, name = "Voice · Collapsed / idle")
@Composable
private fun VoiceCollapsedLightPreview() {
    VoiceStatePreview(themeMode = "light", isListening = false)
}

@Preview(showBackground = true, name = "Voice · Listening")
@Composable
private fun VoiceListeningLightPreview() {
    VoiceStatePreview(themeMode = "light", isListening = true)
}

@Preview(showBackground = true, name = "Voice · Listening / dark")
@Composable
private fun VoiceListeningDarkPreview() {
    VoiceStatePreview(themeMode = "dark", isListening = true)
}

@Composable
private fun VoiceStatePreview(themeMode: String, isListening: Boolean) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(24.dp)) {
                GebetaVoiceWaveformButton(
                    isListening = isListening,
                    amplitude = if (isListening) 0.62f else 0f,
                    isAvailable = true,
                    onToggleListening = {}
                )
            }
        }
    }
}
