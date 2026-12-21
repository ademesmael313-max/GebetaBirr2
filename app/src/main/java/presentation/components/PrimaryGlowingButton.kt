package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * Filled primary action with a soft brand halo. The idle glow stays restrained; pressing the
 * button brightens the rim and lifts the shadow with the same quick spring as its press response.
 */
@Composable
fun PrimaryGlowingButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val glowProgress by animateFloatAsState(
        targetValue = when {
            !enabled -> 0f
            isPressed -> 1f
            else -> 0.24f
        },
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 560f),
        label = "primary-button-glow"
    )
    val shadowElevation by animateDpAsState(
        targetValue = when {
            !enabled -> 0.dp
            isPressed -> 11.dp
            else -> 5.dp
        },
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f),
        label = "primary-button-glow-elevation"
    )

    val glowColor = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(cornerRadius)
    Button(
        onClick = onClick,
        modifier = modifier
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = glowColor.copy(alpha = 0.16f + glowProgress * 0.12f),
                spotColor = glowColor.copy(alpha = 0.22f + glowProgress * 0.32f)
            )
            .drawWithContent {
                drawContent()
                if (enabled) {
                    val stroke = 1.dp.toPx()
                    val radius = cornerRadius.toPx().coerceAtMost(size.height / 2f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.16f + glowProgress * 0.24f),
                                glowColor.copy(alpha = 0.08f + glowProgress * 0.18f),
                                Color.White.copy(alpha = 0.12f + glowProgress * 0.2f)
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height)
                        ),
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(radius),
                        style = Stroke(width = stroke)
                    )
                }
            },
        enabled = enabled,
        shape = shape,
        interactionSource = interactionSource,
        contentPadding = contentPadding,
        content = content
    )
}
