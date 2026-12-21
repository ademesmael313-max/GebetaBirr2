package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

private val LiquidSwitchSizeWidth = 60.dp
private val LiquidSwitchSizeHeight = 48.dp
private val LiquidSwitchTrackWidth = 56.dp
private val LiquidSwitchTrackHeight = 30.dp
private val LiquidSwitchThumbRadius = 11.dp

/** A Material 3 switch with a short-lived elastic blob morph on state changes. */
@Composable
fun GebetaLiquidSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val hapticFeedback = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressedScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 780f),
        label = "liquid-switch-press-scale"
    )
    val thumbPosition = remember { Animatable(if (checked) 1f else 0f) }
    val fillProgress = remember { Animatable(if (checked) 1f else 0f) }
    val bridgeStretch = remember { Animatable(0f) }
    val impactPulse = remember { Animatable(0f) }
    var previousChecked by remember { mutableStateOf(checked) }

    LaunchedEffect(checked) {
        if (previousChecked == checked) return@LaunchedEffect
        previousChecked = checked
        val target = if (checked) 1f else 0f

        coroutineScope {
            launch {
                delay(70)
                thumbPosition.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 365, easing = FastOutSlowInEasing)
                )
            }
            launch {
                delay(135)
                fillProgress.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                )
            }
            launch {
                delay(78)
                bridgeStretch.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
                )
                bridgeStretch.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 245, easing = FastOutSlowInEasing)
                )
            }
            launch {
                delay(205)
                impactPulse.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 65, easing = FastOutSlowInEasing)
                )
                delay(55)
                impactPulse.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 215, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    val switchStateDescription = stringResource(
        if (checked) R.string.switch_state_on else R.string.switch_state_off
    )
    val enabledAlpha = if (enabled) 1f else 0.48f
    val bridgePath = remember { Path() }
    val thumbPath = remember { Path() }

    Canvas(
        modifier = modifier
            .size(width = LiquidSwitchSizeWidth, height = LiquidSwitchSizeHeight)
            .graphicsLayer {
                scaleX = pressedScale
                scaleY = pressedScale
            }
            .semantics(mergeDescendants = true) {
                stateDescription = switchStateDescription
                contentDescription?.let { this.contentDescription = it }
            }
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = { value ->
                    if (enabled && value != checked) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCheckedChange(value)
                    }
                }
            )
    ) {
        val trackWidth = with(this) { LiquidSwitchTrackWidth.toPx() }
        val trackHeight = with(this) { LiquidSwitchTrackHeight.toPx() }
        val trackLeft = (size.width - trackWidth) / 2f
        val trackTop = (size.height - trackHeight) / 2f
        val trackRight = trackLeft + trackWidth
        val centerY = size.height / 2f
        val trackRadius = trackHeight / 2f
        val thumbRadius = with(this) { LiquidSwitchThumbRadius.toPx() }
        val travelStart = trackLeft + thumbRadius + with(this) { 3.dp.toPx() }
        val travelEnd = trackRight - thumbRadius - with(this) { 3.dp.toPx() }
        val position = thumbPosition.value.coerceIn(0f, 1f)
        val fill = fillProgress.value.coerceIn(0f, 1f)
        val stretch = bridgeStretch.value.coerceIn(0f, 1f)
        val impact = impactPulse.value.coerceIn(0f, 1f)
        val thumbCenterX = travelStart + (travelEnd - travelStart) * position
        val fillFrontX = trackLeft + trackWidth * fill
        val thumbRadiusX = thumbRadius * (1f + stretch * 0.78f)
        val thumbRadiusY = thumbRadius * (1f - stretch * 0.27f)
        val offTrackColor = colors.surfaceVariant.copy(alpha = enabledAlpha)
        val activeTrackColor = colors.primaryContainer.copy(alpha = enabledAlpha)
        val thumbColor = lerp(colors.surface, colors.primary, fill).copy(alpha = enabledAlpha)
        val trackOutline = colors.outline.copy(alpha = if (enabled) 0.48f else 0.24f)
        val activeEdgeGlow = colors.primary.copy(alpha = (0.08f + impact * 0.28f) * enabledAlpha)

        drawRoundRect(
            color = offTrackColor,
            topLeft = Offset(trackLeft, trackTop),
            size = Size(trackWidth, trackHeight),
            cornerRadius = CornerRadius(trackRadius, trackRadius)
        )

        val fillWidth = trackWidth * fill
        if (fillWidth > 0.5f) {
            drawRoundRect(
                color = activeTrackColor,
                topLeft = Offset(trackLeft, trackTop),
                size = Size(fillWidth, trackHeight),
                cornerRadius = CornerRadius(trackRadius, trackRadius)
            )
        }

        val bridgeDelta = thumbCenterX - fillFrontX
        if (stretch > 0.01f && abs(bridgeDelta) > with(this) { 1.dp.toPx() }) {
            val bridgeStart = min(fillFrontX, thumbCenterX)
            val bridgeEnd = maxOf(fillFrontX, thumbCenterX)
            val bridgeHalfHeight = with(this) { 2.dp.toPx() } + stretch * with(this) { 2.4.dp.toPx() }
            val bridgeMid = (bridgeStart + bridgeEnd) / 2f
            bridgePath.reset()
            bridgePath.moveTo(bridgeStart, centerY)
            bridgePath.cubicTo(
                bridgeStart + (bridgeMid - bridgeStart) * 0.62f,
                centerY - bridgeHalfHeight,
                bridgeMid + (bridgeEnd - bridgeMid) * 0.35f,
                centerY - bridgeHalfHeight,
                bridgeEnd,
                centerY
            )
            bridgePath.cubicTo(
                bridgeMid + (bridgeEnd - bridgeMid) * 0.35f,
                centerY + bridgeHalfHeight,
                bridgeStart + (bridgeMid - bridgeStart) * 0.62f,
                centerY + bridgeHalfHeight,
                bridgeStart,
                centerY
            )
            bridgePath.close()
            drawPath(path = bridgePath, color = activeTrackColor)
        }

        if (impact > 0.01f) {
            val travelDirection = if (checked) 1f else -1f
            val impactX = (fillFrontX + travelDirection * with(this) { 4.dp.toPx() } * impact)
                .coerceIn(trackLeft + trackRadius * 0.35f, trackRight - trackRadius * 0.35f)
            val dropRadius = with(this) { 1.5.dp.toPx() } * impact
            drawCircle(
                color = colors.primary.copy(alpha = 0.3f * impact * enabledAlpha),
                radius = dropRadius,
                center = Offset(impactX, centerY - trackRadius * 0.72f)
            )
            drawCircle(
                color = colors.tertiary.copy(alpha = 0.42f * impact * enabledAlpha),
                radius = dropRadius * 0.72f,
                center = Offset(
                    impactX - travelDirection * with(this) { 3.dp.toPx() },
                    centerY + trackRadius * 0.68f
                )
            )
            drawCircle(
                color = activeEdgeGlow,
                radius = with(this) { 4.dp.toPx() } * impact,
                center = Offset(impactX, centerY)
            )
        }

        thumbPath.reset()
        thumbPath.moveTo(thumbCenterX + thumbRadiusX, centerY)
        thumbPath.cubicTo(
            thumbCenterX + thumbRadiusX,
            centerY - thumbRadiusY * 0.56f,
            thumbCenterX + thumbRadiusX * 0.56f,
            centerY - thumbRadiusY,
            thumbCenterX,
            centerY - thumbRadiusY
        )
        thumbPath.cubicTo(
            thumbCenterX - thumbRadiusX * 0.56f,
            centerY - thumbRadiusY,
            thumbCenterX - thumbRadiusX,
            centerY - thumbRadiusY * 0.56f,
            thumbCenterX - thumbRadiusX,
            centerY
        )
        thumbPath.cubicTo(
            thumbCenterX - thumbRadiusX,
            centerY + thumbRadiusY * 0.56f,
            thumbCenterX - thumbRadiusX * 0.56f,
            centerY + thumbRadiusY,
            thumbCenterX,
            centerY + thumbRadiusY
        )
        thumbPath.cubicTo(
            thumbCenterX + thumbRadiusX * 0.56f,
            centerY + thumbRadiusY,
            thumbCenterX + thumbRadiusX,
            centerY + thumbRadiusY * 0.56f,
            thumbCenterX + thumbRadiusX,
            centerY
        )
        thumbPath.close()

        drawRoundRect(
            color = colors.primary.copy(alpha = (0.1f + fill * 0.1f) * enabledAlpha),
            topLeft = Offset(trackLeft, trackTop),
            size = Size(trackWidth, trackHeight),
            cornerRadius = CornerRadius(trackRadius, trackRadius),
            style = Stroke(width = with(this) { 2.dp.toPx() })
        )
        drawRoundRect(
            color = trackOutline,
            topLeft = Offset(trackLeft, trackTop),
            size = Size(trackWidth, trackHeight),
            cornerRadius = CornerRadius(trackRadius, trackRadius),
            style = Stroke(width = with(this) { 1.dp.toPx() })
        )
        drawPath(
            path = thumbPath,
            color = colors.primary.copy(
                alpha = (0.1f + fill * 0.12f + impact * 0.12f) * enabledAlpha
            ),
            style = Stroke(width = with(this) { 4.dp.toPx() }, cap = StrokeCap.Round)
        )
        drawPath(path = thumbPath, color = thumbColor)
        drawCircle(
            color = colors.surface.copy(alpha = (0.58f - fill * 0.34f) * enabledAlpha),
            radius = with(this) { 2.2.dp.toPx() } * (1f - stretch * 0.25f),
            center = Offset(
                thumbCenterX - thumbRadiusX * 0.25f,
                centerY - thumbRadiusY * 0.3f
            )
        )
    }
}

@Composable
private fun LiquidSwitchPreview(themeMode: String, checked: Boolean) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(
            modifier = Modifier.size(width = 300.dp, height = 112.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.hide_balances),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = stringResource(
                            if (checked) R.string.switch_state_on else R.string.switch_state_off
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GebetaLiquidSwitch(
                    checked = checked,
                    onCheckedChange = {},
                    contentDescription = stringResource(R.string.hide_balances)
                )
            }
        }
    }
}

@Preview(name = "Light · Liquid switch off", showBackground = true)
@Composable
private fun GebetaLiquidSwitchLightOffPreview() {
    LiquidSwitchPreview(themeMode = "light", checked = false)
}

@Preview(name = "Light · Liquid switch on", showBackground = true)
@Composable
private fun GebetaLiquidSwitchLightOnPreview() {
    LiquidSwitchPreview(themeMode = "light", checked = true)
}

@Preview(name = "Dark · Liquid switch off", showBackground = true)
@Composable
private fun GebetaLiquidSwitchDarkOffPreview() {
    LiquidSwitchPreview(themeMode = "dark", checked = false)
}

@Preview(name = "Dark · Liquid switch on", showBackground = true)
@Composable
private fun GebetaLiquidSwitchDarkOnPreview() {
    LiquidSwitchPreview(themeMode = "dark", checked = true)
}
