package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.BudgetProgress
import com.gebetabirr.ethiopia.domain.model.BudgetThreshold
import com.gebetabirr.ethiopia.domain.model.BudgetUiState
import com.gebetabirr.ethiopia.util.CurrencyUtils
import kotlin.math.abs

@Composable
fun GebetaBudgetProgressCard(
    state: BudgetUiState,
    balancesHidden: Boolean,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val alert = if (balancesHidden) null else state.progressItems
        .filter { it.limitEtb != null && it.threshold != BudgetThreshold.NORMAL }
        .maxByOrNull { it.threshold.ordinal }
    val alertColor = if (alert == null) null else budgetTint(alert.threshold)
    val editDescription = stringResource(R.string.budget_edit_accessibility)
    var showAllProviderBudgets by rememberSaveable { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.budget_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.semantics { contentDescription = editDescription }
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.budget_edit_action))
                }
            }

            if (alert != null && alertColor != null) {
                val bannerText = stringResource(
                    if (alert.threshold == BudgetThreshold.EXCEEDED) {
                        R.string.budget_exceeded_banner
                    } else {
                        R.string.budget_warning_banner
                    }
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = alertColor.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        color = alertColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            BudgetProgressRow(
                progress = state.overall,
                label = stringResource(R.string.budget_overall_label),
                balancesHidden = balancesHidden
            )

            val visibleProviderBudgets = if (showAllProviderBudgets) {
                state.providerBudgets
            } else {
                state.providerBudgets.take(MAX_PROVIDER_ROWS)
            }
            visibleProviderBudgets.forEach { progress ->
                val providerLabel = stringResource(
                    budgetProviderNameResource(progress.providerCode.orEmpty())
                )
                BudgetProgressRow(
                    progress = progress,
                    label = providerLabel,
                    balancesHidden = balancesHidden
                )
            }

            val extraProviderCount = state.providerBudgets.size - MAX_PROVIDER_ROWS
            if (extraProviderCount > 0) {
                TextButton(onClick = { showAllProviderBudgets = !showAllProviderBudgets }) {
                    Text(
                        text = if (showAllProviderBudgets) {
                            stringResource(R.string.budget_show_fewer_providers)
                        } else {
                            stringResource(R.string.budget_more_providers, extraProviderCount)
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            if (!state.hasConfiguredBudgets) {
                Text(
                    text = stringResource(R.string.budget_set_prompt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BudgetProgressRow(
    progress: BudgetProgress,
    label: String,
    balancesHidden: Boolean
) {
    val limit = progress.limitEtb
    val thresholdTint = budgetTint(progress.threshold)
    val animatedTint by animateColorAsState(
        targetValue = thresholdTint,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "budget-threshold-tint"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progress.progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "budget-progress-fraction"
    )
    val hiddenAmount = stringResource(R.string.balance_hidden_placeholder)
    val spentText = if (balancesHidden) hiddenAmount else formatEtb(progress.spentEtb)
    val limitText = limit?.let { if (balancesHidden) hiddenAmount else formatEtb(it) }
    val description = if (balancesHidden) {
        stringResource(R.string.budget_accessibility_hidden, label)
    } else if (limitText != null) {
        stringResource(
            R.string.budget_accessibility_progress,
            label,
            spentText,
            limitText,
            statusLabel(progress.threshold)
        )
    } else {
        stringResource(R.string.budget_accessibility_spent, label, spentText)
    }
    val numberStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (limit != null && !balancesHidden) {
                StatusChip(
                    label = statusLabel(progress.threshold),
                    tint = animatedTint
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = stringResource(R.string.budget_percentage, progress.percentage),
                    style = numberStyle,
                    color = animatedTint,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (limit == null) {
            Text(
                text = stringResource(R.string.budget_spent_this_month, spentText),
                style = numberStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = stringResource(R.string.budget_spent_of_limit, spentText, limitText.orEmpty()),
                style = numberStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!balancesHidden) {
                val remaining = progress.remainingEtb ?: 0.0
                Text(
                    text = stringResource(
                        if (remaining < 0.0) R.string.budget_over_by else R.string.budget_remaining,
                        formatEtb(abs(remaining))
                    ),
                    style = numberStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
                            .background(animatedTint)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, tint: Color) {
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.12f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun statusLabel(threshold: BudgetThreshold): String = stringResource(
    when (threshold) {
        BudgetThreshold.NORMAL -> R.string.budget_status_normal
        BudgetThreshold.WARNING -> R.string.budget_status_warning
        BudgetThreshold.EXCEEDED -> R.string.budget_status_exceeded
    }
)

@Composable
private fun formatEtb(amount: Double): String =
    stringResource(R.string.budget_currency_amount, CurrencyUtils.formatAmount(amount))

@Composable
private fun budgetTint(threshold: BudgetThreshold): Color = when (threshold) {
    BudgetThreshold.NORMAL -> MaterialTheme.colorScheme.primary
    BudgetThreshold.WARNING -> MaterialTheme.colorScheme.secondary
    BudgetThreshold.EXCEEDED -> MaterialTheme.colorScheme.error
}

private const val MAX_PROVIDER_ROWS = 2
