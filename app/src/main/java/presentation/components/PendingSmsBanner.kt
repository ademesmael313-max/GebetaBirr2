package com.gebetabirr.ethiopia.presentation.components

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem

@Composable
fun PendingSmsBanner(
    item: SmsReviewItem,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    val bankName = item.suggestedBankCode?.let { BankRegistry.findByCode(it)?.name } ?: item.sender
    Card(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(item.id, swipeThreshold) {
                var drag = 0f
                var handled = false
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f; handled = false },
                    onHorizontalDrag = { change, amount ->
                        drag += amount
                        change.consume()
                        if (!handled && drag >= swipeThreshold) {
                            handled = true
                        } else if (!handled && drag <= -swipeThreshold) {
                            handled = true
                        }
                    },
                    onDragEnd = {
                        if (drag >= swipeThreshold) onApprove()
                        else if (drag <= -swipeThreshold) onDismiss()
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
