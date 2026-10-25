package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A swipeable category dock whose glass pill tracks the drag before snapping to a filter. */
@Composable
fun MorphingFilterDock(
    options: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    playLaunchSweep: Boolean = false
) {
    if (options.isEmpty()) return

    val lastIndex = options.lastIndex
    val safeSelectedIndex = selectedIndex.coerceIn(0, lastIndex)
    val currentOnSelected by rememberUpdatedState(onSelectedIndexChange)
    val position = remember(options.size) { Animatable(safeSelectedIndex.toFloat()) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var isDragging by remember(options.size) { mutableStateOf(false) }
    var hasPlayedLaunchSweep by remember(options.size) { mutableStateOf(false) }
    val settleSpec = spring<Float>(dampingRatio = 0.72f, stiffness = 420f)

    LaunchedEffect(safeSelectedIndex, playLaunchSweep) {
        if (playLaunchSweep && !hasPlayedLaunchSweep) {
            hasPlayedLaunchSweep = true
            position.snapTo(-0.28f)
            position.animateTo(safeSelectedIndex.toFloat(), settleSpec)
        } else if (!isDragging) {
            position.animateTo(safeSelectedIndex.toFloat(), settleSpec)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(50.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f),
                shape = RoundedCornerShape(50.dp)
            )
    ) {
        val segmentWidth = maxWidth / options.size
        val segmentWidthPx = with(density) { segmentWidth.toPx().coerceAtLeast(1f) }
        val currentPosition = position.value

        Box(
            modifier = Modifier
                .offset(x = segmentWidth * currentPosition)
                .width(segmentWidth)
                .fillMaxHeight()
                .padding(3.dp)
                .clip(RoundedCornerShape(50.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.17f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    shape = RoundedCornerShape(50.dp)
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(options.size, segmentWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val start = (offset.x / segmentWidthPx).coerceIn(0f, lastIndex.toFloat())
                            currentOnSelected(start.roundToInt())
                            scope.launch { position.snapTo(start) }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (position.value + dragAmount / segmentWidthPx)
                                .coerceIn(0f, lastIndex.toFloat())
                            scope.launch { position.snapTo(next) }
                            currentOnSelected(next.roundToInt())
                        },
                        onDragEnd = {
                            isDragging = false
                            val target = position.value.roundToInt().coerceIn(0, lastIndex)
                            currentOnSelected(target)
                            scope.launch { position.animateTo(target.toFloat(), settleSpec) }
                        },
                        onDragCancel = {
                            isDragging = false
                            scope.launch {
                                position.animateTo(safeSelectedIndex.toFloat(), settleSpec)
                            }
                        }
                    )
                }
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                options.forEachIndexed { index, label ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(
                                selected = index == safeSelectedIndex,
                                onClick = { currentOnSelected(index) },
                                role = Role.Tab
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (index == safeSelectedIndex) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (index == safeSelectedIndex) FontWeight.SemiBold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
