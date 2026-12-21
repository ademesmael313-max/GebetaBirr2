package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingFlat
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.presentation.components.GebetaOdometerText
import com.gebetabirr.ethiopia.presentation.components.GebetaPrivacyBalanceText
import java.text.NumberFormat
import java.util.Locale

private val HeroGreen = Color(0xFF1E9E6A)
private val HeroRed = Color(0xFFE0563F)

/**
 * The top of the dashboard: one verdict, one number, and the next action.
 *
 * Everything else on the screen is detail. This card answers three questions in order - am I up,
 * how much, and is there anything waiting for me - so the user does not have to scroll to find out
 * whether today's news is good.
 */
@Composable
fun PropFirmHeroCard(state: PropFirmUiState, modifier: Modifier = Modifier) {
    val net = state.insights.netUsd
    val positive = state.insights.isProfit
    val accent = if (positive) HeroGreen else HeroRed
    val ready = state.eligiblePayouts

    val headline = when (state.headline) {
        PropFirmHeadline.PAYOUT_READY -> stringResource(R.string.prop_firm_hero_payout_ready)
        PropFirmHeadline.MONEY_GOING_OUT -> stringResource(R.string.prop_firm_hero_going_out)
        PropFirmHeadline.AHEAD -> stringResource(R.string.prop_firm_hero_ahead)
        PropFirmHeadline.BEHIND -> stringResource(R.string.prop_firm_hero_behind)
        PropFirmHeadline.NEEDS_IMPORT -> stringResource(R.string.prop_firm_hero_needs_import)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Box(
            Modifier.background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.13f), Color.Transparent)
                )
            )
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when (state.headline) {
                            PropFirmHeadline.PAYOUT_READY -> Icons.Default.Bolt
                            PropFirmHeadline.AHEAD -> Icons.Default.TrendingUp
                            PropFirmHeadline.BEHIND, PropFirmHeadline.MONEY_GOING_OUT ->
                                Icons.Default.TrendingDown
                            PropFirmHeadline.NEEDS_IMPORT -> Icons.Default.TrendingFlat
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        headline,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }

                Spacer(Modifier.height(8.dp))
                GebetaOdometerText(
                    formattedValue = moneyText(net, signed = true),
                    isHidden = state.balancesHidden,
                    hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                    color = MaterialTheme.colorScheme.onSurface,
                    numericValue = net,
                    staggerIndex = 0
                )
                Text(
                    stringResource(R.string.prop_firm_hero_net_caption),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroPill(
                        label = stringResource(R.string.prop_firm_total_spent),
                        amount = state.summary.spentUsd,
                        isHidden = state.balancesHidden,
                        accent = HeroRed.copy(alpha = 0.9f),
                        modifier = Modifier.weight(1f),
                        staggerIndex = 1
                    )
                    HeroPill(
                        label = stringResource(R.string.prop_firm_total_payouts),
                        amount = state.summary.payoutsUsd,
                        isHidden = state.balancesHidden,
                        accent = HeroGreen,
                        modifier = Modifier.weight(1f),
                        staggerIndex = 2
                    )
                }

                // The single most actionable line: what is waiting, and where.
                if (ready.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulsingHalo(color = HeroGreen)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(
                                R.string.prop_firm_hero_ready_detail,
                                ready.size,
                                PropFirmRegistry.displayName(ready.first().firmCode)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = HeroGreen
                        )
                    }
                }
            }
        }
    }
}

/** Firm logos in a small overlapping cluster - the "which firms am I in" answer at a glance. */
@Composable
fun FirmAvatarCluster(firmCodes: List<String>, modifier: Modifier = Modifier) {
    if (firmCodes.isEmpty()) return
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        firmCodes.take(4).forEachIndexed { index, code ->
            Box(
                Modifier
                    .padding(start = if (index == 0) 0.dp else (-10).dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
            ) {
                FirmLogo(firmCode = code, size = 26.dp)
            }
        }
        if (firmCodes.size > 4) {
            Spacer(Modifier.width(6.dp))
            Text(
                "+${firmCodes.size - 4}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HeroPill(
    label: String,
    amount: Double,
    isHidden: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    staggerIndex: Int = 0
) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Column {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GebetaOdometerText(
                formattedValue = moneyText(amount),
                isHidden = isHidden,
                hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                numericValue = amount,
                staggerIndex = staggerIndex
            )
        }
    }
}

/**
 * Month-by-month spend against payouts.
 *
 * Bars are measured against the worst month so the shape is readable even when the numbers are
 * small. A month with no payout is marked, because a wall of empty payout bars is the point.
 */
@Composable
fun SpendingCard(
    spending: com.gebetabirr.ethiopia.domain.util.PropFirmSpending,
    modifier: Modifier = Modifier,
    isHidden: Boolean = false
) {
    if (!spending.hasMonths) return
    val accent = HeroRed
    val worstSpend = spending.months.maxOf { it.spentUsd }.takeIf { it > 0.0 } ?: 1.0

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.prop_firm_spending_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.prop_firm_spending_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (spending.monthsWithoutPayout >= 2) {
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(
                        R.string.prop_firm_spending_no_payout_streak,
                        spending.monthsWithoutPayout
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }

            Spacer(Modifier.height(12.dp))
            // Newest first: the recent months are what the trader can still act on.
            spending.months.takeLast(6).reversed().forEachIndexed { monthIndex, month ->
                key(month.monthStart) {
                    val fraction = rememberGrowFraction(
                        (month.spentUsd / worstSpend).toFloat()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            monthLabel(month.monthStart),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(62.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(fraction)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(accent.copy(alpha = 0.75f))
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.width(78.dp)
                        ) {
                            GebetaOdometerText(
                                formattedValue = moneyText(month.spentUsd),
                                isHidden = isHidden,
                                hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accent,
                                numericValue = month.spentUsd,
                                staggerIndex = monthIndex * 2
                            )
                            if (month.payoutsUsd > 0.0) {
                                GebetaOdometerText(
                                    formattedValue = "+${moneyText(month.payoutsUsd)}",
                                    isHidden = isHidden,
                                    hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HeroGreen,
                                    numericValue = month.payoutsUsd,
                                    staggerIndex = monthIndex * 2 + 1
                                )
                            } else {
                                Text(
                                    stringResource(R.string.prop_firm_spending_nothing_back),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (month.spendIncomplete) {
                        Text(
                            "  " + stringResource(R.string.prop_firm_spending_incomplete),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            spending.averageMonthlySpendUsd?.let { average ->
                Spacer(Modifier.height(2.dp))
                GebetaPrivacyBalanceText(
                    text = stringResource(
                        R.string.prop_firm_spending_average,
                        moneyText(average)
                    ),
                    isHidden = isHidden,
                    hiddenPlaceholder = stringResource(
                        R.string.prop_firm_spending_average,
                        stringResource(R.string.balance_hidden_placeholder)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    staggerIndex = 12
                )
            }
        }
    }
}

/** "$1,234" or "+$1,234" / "−$1,234", with cents only when they exist. */
internal fun moneyText(value: Double, signed: Boolean = false): String {
    val format = NumberFormat.getNumberInstance(Locale.US)
    format.maximumFractionDigits = if (value % 1.0 == 0.0) 0 else 2
    val body = format.format(Math.abs(value))
    val sign = when {
        !signed -> if (value < 0) "−" else ""
        value > 0 -> "+"
        value < 0 -> "−"
        else -> ""
    }
    return sign + "$" + body
}

private fun monthLabel(epochMs: Long): String =
    java.text.SimpleDateFormat("MMM yyyy", Locale.US).format(java.util.Date(epochMs))
