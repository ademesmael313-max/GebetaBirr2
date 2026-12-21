package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.presentation.components.GebetaOdometerText
import com.gebetabirr.ethiopia.presentation.components.GebetaPrivacyBalanceText
import com.gebetabirr.ethiopia.domain.util.PayoutStanding
import com.gebetabirr.ethiopia.domain.util.PropFirmEquityPoint
import com.gebetabirr.ethiopia.domain.util.PropFirmFirmResult
import com.gebetabirr.ethiopia.domain.util.PropFirmInsights
import com.gebetabirr.ethiopia.domain.util.PropFirmPayoutWindow
import java.text.NumberFormat
import java.util.Locale

private fun money(value: Double): String {
    val format = NumberFormat.getNumberInstance(Locale.US)
    format.maximumFractionDigits = if (value == value.toLong().toDouble()) 0 else 2
    return "$" + format.format(value)
}

private fun signed(value: Double): String = (if (value >= 0) "+" else "−") + money(Math.abs(value))

private val GREEN = Color(0xFF2E7D32)
private val RED = Color(0xFFC62828)

/**
 * The verdict card: breakeven in one sentence, plus the two numbers nobody computes.
 *
 * "Cost per funded account" is the uncomfortable one - it answers whether four cheap challenges
 * beat one expensive one - so it is shown even when it is not flattering.
 */
@Composable
fun BreakevenCard(
    insights: PropFirmInsights,
    purchasesMissingAmount: Int,
    isHidden: Boolean = false
) {
    val hiddenAmount = stringResource(R.string.balance_hidden_placeholder)
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (insights.isProfit) GREEN.copy(alpha = 0.35f) else RED.copy(alpha = 0.35f)
        )
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (insights.isProfit) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                    contentDescription = null,
                    tint = if (insights.isProfit) GREEN else RED,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.prop_firm_breakeven_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            val verdictString = if (insights.isProfit) {
                R.string.prop_firm_breakeven_ahead
            } else {
                R.string.prop_firm_breakeven_behind
            }
            val verdictAmount = if (insights.isProfit) insights.netUsd else -insights.netUsd
            GebetaPrivacyBalanceText(
                text = stringResource(verdictString, money(verdictAmount)),
                isHidden = isHidden,
                hiddenPlaceholder = stringResource(verdictString, hiddenAmount),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (insights.isProfit) GREEN else RED,
                staggerIndex = 0
            )

            insights.costPerFundedAccount?.let { cost ->
                Spacer(Modifier.height(10.dp))
                GebetaPrivacyBalanceText(
                    text = stringResource(R.string.prop_firm_cost_per_funded, money(cost)),
                    isHidden = isHidden,
                    hiddenPlaceholder = stringResource(
                        R.string.prop_firm_cost_per_funded,
                        hiddenAmount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    staggerIndex = 1
                )
            }
            if (insights.accountsInPlay > 0) {
                Spacer(Modifier.height(6.dp))
                InfoLine(
                    stringResource(R.string.prop_firm_in_play, insights.accountsInPlay)
                )
            }
            insights.bestPayoutUsd?.let { best ->
                insights.bestPayoutFirm?.let { firm ->
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FirmLogo(firmCode = firm, size = 22.dp)
                        Spacer(Modifier.width(7.dp))
                        GebetaPrivacyBalanceText(
                            text = stringResource(
                                R.string.prop_firm_best_payout,
                                money(best),
                                PropFirmRegistry.displayName(firm)
                            ),
                            isHidden = isHidden,
                            hiddenPlaceholder = stringResource(
                                R.string.prop_firm_best_payout,
                                hiddenAmount,
                                PropFirmRegistry.displayName(firm)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            staggerIndex = 2
                        )
                    }
                }
            }
            if (purchasesMissingAmount > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.prop_firm_breakeven_partial, purchasesMissingAmount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * One firm per row, ranked by net result. This is the card that says "the firm you keep buying
 * from has paid you nothing in six attempts".
 */
@Composable
fun FirmLeaderboardCard(firms: List<PropFirmFirmResult>, isHidden: Boolean = false) {
    if (firms.isEmpty()) return
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.prop_firm_leaderboard_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.prop_firm_leaderboard_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            firms.forEachIndexed { index, firm ->
                key(firm.firmCode) {
                    FirmRow(
                        firm = firm,
                        rank = index + 1,
                        isHidden = isHidden,
                        staggerIndex = index * 2
                    )
                    if (index != firms.lastIndex) Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun FirmRow(
    firm: PropFirmFirmResult,
    rank: Int,
    isHidden: Boolean,
    staggerIndex: Int
) {
    val color = if (firm.isProfit) GREEN else RED
    val hiddenAmount = stringResource(R.string.balance_hidden_placeholder)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$rank",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(16.dp)
            )
            FirmLogo(firmCode = firm.firmCode, size = 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    PropFirmRegistry.displayName(firm.firmCode),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(
                        R.string.prop_firm_leaderboard_counts,
                        firm.accountsBought,
                        firm.accountsFunded
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                GebetaOdometerText(
                    formattedValue = signed(firm.netUsd),
                    isHidden = isHidden,
                    hiddenPlaceholder = hiddenAmount,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = color,
                    numericValue = firm.netUsd,
                    staggerIndex = staggerIndex
                )
                GebetaPrivacyBalanceText(
                    text = stringResource(
                        R.string.prop_firm_leaderboard_inout,
                        money(firm.spentUsd),
                        money(firm.payoutsUsd)
                    ),
                    isHidden = isHidden,
                    hiddenPlaceholder = stringResource(
                        R.string.prop_firm_leaderboard_inout,
                        hiddenAmount,
                        hiddenAmount
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    staggerIndex = staggerIndex + 1
                )
            }
        }
        firm.passRate?.let { rate ->
            Spacer(Modifier.height(5.dp))
            val grown = rememberGrowFraction(rate.toFloat())
            LinearProgressIndicator(
                progress = { grown },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 44.dp)
                    .height(4.dp)
                    .clip(CircleShape),
                color = if (firm.isProfit) GREEN else MaterialTheme.colorScheme.outline,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

/**
 * Cumulative net value over time. Declines are spend, rises are payouts, so the shape is the
 * story: a line that only turns up in month five says more than any total.
 */
@Composable
fun EquityCurveCard(points: List<PropFirmEquityPoint>, isHidden: Boolean = false) {
    if (points.size < 2) return
    val lineColor = if (points.last().cumulativeUsd >= 0) GREEN else RED
    val zeroColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val fillColor = lineColor.copy(alpha = 0.14f)

    val values = points.map { it.cumulativeUsd }
    val min = minOf(values.min(), 0.0)
    val max = maxOf(values.max(), 0.0)
    val span = (max - min).takeIf { it > 0.0 } ?: 1.0

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.prop_firm_equity_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.prop_firm_equity_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))

            // The line draws itself in, so the shape registers instead of just sitting there.
            val reveal = rememberGrowFraction(1f, delayMillis = 120)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {
                val w = size.width
                val h = size.height
                fun yFor(value: Double) = (h - ((value - min) / span) * h).toFloat()
                val stepX = if (points.size == 1) 0f else w / (points.size - 1)

                // zero line, the breakeven marker
                if (min < 0 && max > 0) {
                    val y0 = yFor(0.0)
                    drawLine(
                        color = zeroColor,
                        start = Offset(0f, y0),
                        end = Offset(w, y0),
                        strokeWidth = 1f
                    )
                }

                val path = Path()
                val visible = (points.size * reveal).toInt().coerceAtLeast(1)
                points.take(visible).forEachIndexed { index, point ->
                    val x = index * stepX
                    val y = yFor(point.cumulativeUsd)
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = lineColor, style = Stroke(width = 3f))

                // soft area under the curve for depth
                val area = Path().apply {
                    addPath(path)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(area, color = fillColor)

                val lastX = (points.size - 1) * stepX
                drawCircle(
                    color = lineColor,
                    radius = 4f,
                    center = Offset(lastX, yFor(points.last().cumulativeUsd))
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    formatDate(points.first().at),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GebetaOdometerText(
                    formattedValue = signed(points.last().cumulativeUsd),
                    isHidden = isHidden,
                    hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = lineColor,
                    numericValue = points.last().cumulativeUsd
                )
                Text(
                    formatDate(points.last().at),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * When each funded account can next request a payout. This is the card that makes the tracker
 * useful on a normal Tuesday rather than only on import day.
 */
@Composable
fun PayoutWindowCard(windows: List<PropFirmPayoutWindow>) {
    val funded = windows.filter { it.standing != PayoutStanding.NOT_FUNDED }
    if (funded.isEmpty()) return

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AccessTime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.prop_firm_payout_window_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(10.dp))

            funded.forEach { window ->
                val eligible = window.standing == PayoutStanding.ELIGIBLE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(
                                if (eligible) GREEN else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(50)
                            )
                    )
                    Spacer(Modifier.width(10.dp))
                    if (window.standing == PayoutStanding.ELIGIBLE) {
                        PulsingHalo(color = GREEN)
                    } else {
                        Spacer(Modifier.width(19.dp))
                    }
                    Spacer(Modifier.width(7.dp))
                    FirmLogo(firmCode = window.firmCode, size = 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            PropFirmRegistry.displayName(window.firmCode),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            if (eligible) {
                                stringResource(R.string.prop_firm_payout_now)
                            } else {
                                stringResource(
                                    R.string.prop_firm_payout_in_days,
                                    window.daysUntilEligible
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (eligible) GREEN else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    window.expectedArrivalAt?.let { arrival ->
                        Text(
                            formatDate(arrival),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.prop_firm_payout_window_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatDate(epochMs: Long): String =
    java.text.SimpleDateFormat("d MMM yyyy", Locale.US).format(java.util.Date(epochMs))
