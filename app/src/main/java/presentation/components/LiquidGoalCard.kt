package com.gebetabirr.ethiopia.presentation.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.SavingsGoal
import com.gebetabirr.ethiopia.util.CurrencyUtils
import kotlin.math.sin

@Composable
fun LiquidGoalCard(
    goal: SavingsGoal,
    hidden: Boolean,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val sensorManager = remember(context) {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    var tilt by remember { mutableFloatStateOf(0f) }
    val waveTransition = rememberInfiniteTransition(label = "savings-goal-wave")
    val phase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "liquid-wave-phase"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = goal.progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "savings-goal-progress"
    )

    DisposableEffect(sensorManager) {
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.isNotEmpty()) {
                    tilt = (event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-0.55f, 0.55f)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sensorManager?.unregisterListener(listener) }
    }

    val liquidTop = colorScheme.primary.copy(alpha = 0.30f)
    val liquidBottom = colorScheme.secondary.copy(alpha = 0.72f)
    val waveLine = colorScheme.primary.copy(alpha = 0.72f)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.savings_goal),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(goal.title, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit_goal))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.CenterStart
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    val baseY = size.height * (1f - animatedProgress)
                    val amplitude = 7.dp.toPx()
                    val tiltOffset = tilt * size.width * 0.045f
                    val wavePath = Path().apply {
                        moveTo(0f, baseY + sin(phase) * amplitude + tiltOffset)
                        cubicTo(
                            size.width * 0.25f,
                            baseY + sin(phase + 1.2f) * amplitude + tiltOffset,
                            size.width * 0.72f,
                            baseY + sin(phase + 3.1f) * amplitude + tiltOffset,
                            size.width,
                            baseY + sin(phase + 4.7f) * amplitude + tiltOffset
                        )
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(
                        wavePath,
                        Brush.verticalGradient(
                            colors = listOf(liquidTop, liquidBottom),
                            startY = baseY.coerceAtLeast(0f),
                            endY = size.height
                        )
                    )
                    val crest = Path().apply {
                        moveTo(0f, baseY + sin(phase) * amplitude + tiltOffset)
                        cubicTo(
                            size.width * 0.25f,
                            baseY + sin(phase + 1.2f) * amplitude + tiltOffset,
                            size.width * 0.72f,
                            baseY + sin(phase + 3.1f) * amplitude + tiltOffset,
                            size.width,
                            baseY + sin(phase + 4.7f) * amplitude + tiltOffset
                        )
                    }
                    drawPath(crest, waveLine, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                }
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        "${(animatedProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.onSurface
                    )
                    Text(
                        "${CurrencyUtils.formatAmountHidden(goal.savedAmount, hidden)} / " +
                            CurrencyUtils.formatAmountHidden(goal.targetAmount, hidden) + " ETB",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
