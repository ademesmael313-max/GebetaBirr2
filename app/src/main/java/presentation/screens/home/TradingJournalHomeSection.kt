package com.gebetabirr.ethiopia.presentation.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.TradeJournalEntry
import com.gebetabirr.ethiopia.domain.model.TradeOutcome
import com.gebetabirr.ethiopia.domain.model.TradeSide
import com.gebetabirr.ethiopia.domain.util.TradeJournalAnalytics
import com.gebetabirr.ethiopia.presentation.components.SectionHeader
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun TradingJournalHomeSection(
    entries: List<TradeJournalEntry>,
    hidden: Boolean,
    onOpenJournal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stats = remember(entries) { TradeJournalAnalytics.calculate(entries) }
    val recentEntries = remember(entries) {
        entries.sortedByDescending { it.tradeTimeEpochMs }.take(HOME_RECENT_TRADE_LIMIT)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = stringResource(R.string.trade_journal_title),
            subtitle = stringResource(R.string.trade_journal_home_desc),
            countLabel = entries.size.takeIf { it > 0 }?.toString(),
            actionLabel = stringResource(
                if (entries.isEmpty()) R.string.trade_journal_add else R.string.view_all
            ),
            onActionClick = onOpenJournal
        )

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.trade_journal_pnl),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            )
                            Text(
                                text = if (hidden) HIDDEN_JOURNAL_AMOUNT else formatJournalMoney(stats.pnl),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (hidden) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    when {
                                        stats.pnl > 0.0 -> Color(0xFF16865B)
                                        stats.pnl < 0.0 -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.trade_journal_win_rate),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            )
                            Text(
                                text = stats.winRatePercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                if (entries.isEmpty()) {
                    Text(
                        text = stringResource(R.string.trade_journal_home_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JournalHomeMetric(
                            label = stringResource(R.string.trade_journal_trades),
                            value = entries.size.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        JournalHomeMetric(
                            label = stringResource(R.string.trade_journal_closed_trades),
                            value = stats.closedTrades.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = stringResource(R.string.trade_journal_recent_trades),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    recentEntries.forEachIndexed { index, entry ->
                        if (index > 0) {
                            androidx.compose.material3.HorizontalDivider()
                        }
                        RecentJournalTrade(entry, hidden)
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalHomeMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun RecentJournalTrade(entry: TradeJournalEntry, hidden: Boolean) {
    val outcomeColor = when (entry.outcome) {
        TradeOutcome.WIN -> MaterialTheme.colorScheme.tertiary
        TradeOutcome.LOSS -> MaterialTheme.colorScheme.error
        TradeOutcome.BREAKEVEN -> MaterialTheme.colorScheme.onSurfaceVariant
        TradeOutcome.OPEN -> MaterialTheme.colorScheme.primary
    }
    val outcomeLabel = when (entry.outcome) {
        TradeOutcome.WIN -> stringResource(R.string.trade_journal_result_win)
        TradeOutcome.LOSS -> stringResource(R.string.trade_journal_result_loss)
        TradeOutcome.BREAKEVEN -> stringResource(R.string.trade_journal_result_breakeven)
        TradeOutcome.OPEN -> stringResource(R.string.trade_journal_result_open)
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = outcomeColor.copy(alpha = 0.13f)
        ) {
            Icon(
                imageVector = Icons.Rounded.ShowChart,
                contentDescription = null,
                tint = outcomeColor,
                modifier = Modifier.padding(9.dp).size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${entry.symbol} • ${if (entry.side == TradeSide.LONG) stringResource(R.string.trade_journal_long) else stringResource(R.string.trade_journal_short)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatJournalDate(entry.tradeTimeEpochMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (hidden) HIDDEN_JOURNAL_AMOUNT else (entry.pnl?.let(::formatJournalMoney) ?: "—"),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else outcomeColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = outcomeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = outcomeColor
            )
        }
    }
}

private fun formatJournalMoney(value: Double): String =
    NumberFormat.getCurrencyInstance(Locale.US).format(value)

private fun formatJournalDate(timestamp: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))

private const val HOME_RECENT_TRADE_LIMIT = 3
private const val HIDDEN_JOURNAL_AMOUNT = "••••••"
