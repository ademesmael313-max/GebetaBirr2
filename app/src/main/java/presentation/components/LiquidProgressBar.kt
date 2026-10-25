package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import kotlin.math.sin

@Composable
fun LiquidProgressBar(
    progress: Float,
    isOverLimit: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "liquid-limit-wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "limit-wave-phase"
    )
    val background = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
    val fillStart = if (isOverLimit) MaterialTheme.colorScheme.error.copy(alpha = 0.65f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val fillEnd = if (isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
    val crestColor = if (isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
            .clip(RoundedCornerShape(12.dp))
    ) {
        drawRect(background)
        val fillWidth = size.width * progress.coerceIn(0f, 1f)
        if (fillWidth <= 0f) return@Canvas
        val centerY = size.height * 0.52f
        val amplitude = size.height * 0.16f
        val segments = 14
        val wave = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, centerY + sin(phase) * amplitude)
            for (segment in 1..segments) {
                val x = fillWidth * segment / segments
                val y = centerY + sin(phase + segment * 0.75f) * amplitude
                lineTo(x, y)
            }
            lineTo(fillWidth, size.height)
            close()
        }
        drawPath(
            wave,
            Brush.verticalGradient(colors = listOf(fillStart, fillEnd), endY = size.height)
        )
        val crest = Path().apply {
            moveTo(0f, centerY + sin(phase) * amplitude)
            for (segment in 1..segments) {
                lineTo(
                    fillWidth * segment / segments,
                    centerY + sin(phase + segment * 0.75f) * amplitude
                )
            }
        }
        drawPath(crest, crestColor, style = Stroke(width = 1.5.dp.toPx()))
    }
}
