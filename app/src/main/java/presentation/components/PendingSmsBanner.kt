package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun PendingSmsBanner(
    item: SmsReviewItem,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    val cardWidthPx = remember(item.id) { mutableFloatStateOf(1f) }
    val swipeOffset = remember(item.id) { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    val bankName = item.suggestedBankCode?.let { BankRegistry.findByCode(it)?.name } ?: item.sender
    Card(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { cardWidthPx.floatValue = it.width.coerceAtLeast(1).toFloat() }
            .graphicsLayer {
                val progress = (swipeOffset.value / swipeThreshold).coerceIn(-1f, 1f)
                translationX = swipeOffset.value
                rotationZ = progress * 2.4f
                alpha = (1f - abs(swipeOffset.value) / (cardWidthPx.floatValue * 1.25f))
                    .coerceIn(0.2f, 1f)
            }
            .pointerInput(item.id, swipeThreshold, cardWidthPx.floatValue) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = swipeOffset.value },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        val targetOffset =
                            (drag + amount).coerceIn(-cardWidthPx.floatValue, cardWidthPx.floatValue)
                        drag = targetOffset
                        coroutineScope.launch { swipeOffset.snapTo(targetOffset) }
                    },
                    onDragEnd = {
                        if (abs(drag) >= swipeThreshold) {
                            val approve = drag > 0f
                            coroutineScope.launch {
                                swipeOffset.animateTo(
                                    targetValue = if (approve) cardWidthPx.floatValue else -cardWidthPx.floatValue,
                                    animationSpec = tween(210, easing = FastOutSlowInEasing)
                                )
                                if (approve) onApprove() else onDismiss()
                                delay(120L)
                                swipeOffset.snapTo(0f)
                            }
                        } else {
                            coroutineScope.launch {
                                swipeOffset.animateTo(
                                    0f,
                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            swipeOffset.animateTo(
                                0f,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)
                            )
                        }
                    }
                )
            },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.uncategorized_item_detected),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    bankName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            Text(
                item.body.replace(Regex("\\s+"), " ").trim(),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                stringResource(R.string.sms_banner_swipe_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.82f)
            )
            Text(
                stringResource(R.string.sms_local_processing),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.72f)
            )
            Text(
                stringResource(R.string.tap_to_review),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onReview),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
