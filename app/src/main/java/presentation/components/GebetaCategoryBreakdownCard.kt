package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.MonthlyCategoryBreakdownItem
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds
import com.gebetabirr.ethiopia.util.CurrencyUtils
import kotlin.math.roundToInt

/** Local monthly spending overview. Tapping a row selects that category in Transactions. */
@Composable
fun GebetaCategoryBreakdownCard(
    items: List<MonthlyCategoryBreakdownItem>,
    customTags: List<CustomTransactionTag>,
    isBalanceHidden: Boolean,
    onCategoryClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = transactionCategoryOptions(customTags)
    val hiddenAmount = stringResource(R.string.balance_hidden_placeholder)
    val surfaceShape = RoundedCornerShape(22.dp)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = surfaceShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.category_breakdown_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.category_breakdown_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (items.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = stringResource(R.string.category_breakdown_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEachIndexed { index, item ->
                        val option = options.firstOrNull { it.id == item.categoryId }
                            ?: options.first { it.id == TransactionCategoryIds.UNCATEGORIZED }
                        val label = item.customName?.takeIf { item.categoryId.startsWith(TransactionCategoryIds.CUSTOM_PREFIX) }
                            ?: option.label
                        val percentage = (item.shareFraction.coerceIn(0f, 1f) * 100f).roundToInt()
                        val percentageText = stringResource(R.string.budget_percentage, percentage)
                        val amountText = if (isBalanceHidden) {
                            hiddenAmount
                        } else {
                            stringResource(
                                R.string.budget_currency_amount,
                                CurrencyUtils.formatAmount(item.totalEtb)
                            )
                        }
                        val amountAccessibility = if (isBalanceHidden) {
                            stringResource(R.string.category_breakdown_hidden_amount_accessibility)
                        } else {
                            amountText
                        }
                        val rowDescription = stringResource(
                            R.string.category_breakdown_row_accessibility,
                            label,
                            amountAccessibility,
                            percentageText
                        )
                        CategoryBreakdownRow(
                            item = item,
                            label = label,
                            icon = option.icon,
                            tint = option.tint,
                            amountText = amountText,
                            percentageText = percentageText,
                            rowDescription = rowDescription,
                            index = index,
                            onClick = { onCategoryClick(item.categoryId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    item: MonthlyCategoryBreakdownItem,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    amountText: String,
    percentageText: String,
    rowDescription: String,
    index: Int,
    onClick: () -> Unit
) {
    var hasEntered by remember(item.categoryId) { mutableStateOf(false) }
    LaunchedEffect(item.categoryId) { hasEntered = true }
    val progress by animateFloatAsState(
        targetValue = if (hasEntered) item.shareFraction.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(
            durationMillis = 620,
            delayMillis = index * 35,
            easing = FastOutSlowInEasing
        ),
        label = "category-breakdown-progress-${item.categoryId}"
    )
    val rowShape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = rowDescription }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = tint.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(Modifier.width(9.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = percentageText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 44.dp, end = 4.dp, top = 2.dp)
                .height(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(tint)
                    .graphicsLayer { alpha = 0.94f }
            )
        }
    }
}
