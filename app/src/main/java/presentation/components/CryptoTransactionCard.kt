package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.DateUtils

@Composable
fun CryptoTransactionCard(
    transaction: CryptoTransaction,
    modifier: Modifier = Modifier
) {
    val incoming = transaction.isIncoming
    val directionColor = if (incoming) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.error
    }
    val title = when (transaction.kind) {
        "deposit" -> stringResource(R.string.crypto_activity_deposit)
        "withdrawal" -> stringResource(R.string.crypto_activity_withdrawal)
        "fiat_deposit" -> stringResource(R.string.crypto_activity_fiat_deposit)
        "fiat_withdrawal" -> stringResource(R.string.crypto_activity_fiat_withdrawal)
        "fiat_buy" -> stringResource(R.string.crypto_activity_fiat_buy)
        "fiat_sell" -> stringResource(R.string.crypto_activity_fiat_sell)
        else -> stringResource(R.string.crypto_activity_binance_pay)
    }
    val amountSign = if (incoming) "+" else "−"
    val counterpartyDetail = if (transaction.counterparty.isNullOrBlank()) {
        null
    } else {
        stringResource(
            if (incoming) R.string.crypto_activity_from else R.string.crypto_activity_to,
            transaction.counterparty
        )
    }
    val feeDetail = if (!transaction.feeAmount.isNullOrBlank() && !transaction.feeAsset.isNullOrBlank()) {
        stringResource(R.string.crypto_activity_fee, transaction.feeAmount, transaction.feeAsset)
    } else {
        null
    }
    val details = listOfNotNull(
        transaction.details?.takeIf(String::isNotBlank),
        counterpartyDetail,
        feeDetail
    ).joinToString(" · ")
    val exchangeName = CryptoExchange.entries
        .firstOrNull { it.code.equals(transaction.exchangeCode, ignoreCase = true) }
        ?.displayName
        ?: transaction.exchangeCode

    Card(
        modifier = modifier
            .animateContentSize(animationSpec = tween(220))
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(directionColor.copy(alpha = 0.12f), RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (incoming) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                        contentDescription = null,
                        tint = directionColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        DateUtils.formatDateTime(
                            transaction.timestampEpochMs,
                            LocalCalendarSystem.current,
                            LocalCalendarLocale.current
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = directionColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        "$amountSign${transaction.amount} ${transaction.asset}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = directionColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }
            }

            transaction.secondaryAmount?.let { amount ->
                val secondarySign = if (transaction.secondaryIsIncoming == true) "+" else "−"
                Surface(
                    modifier = Modifier.padding(start = 55.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                ) {
                    Text(
                        "$secondarySign$amount ${transaction.secondaryAsset.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        stringResource(R.string.crypto_activity_status, transaction.status),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                ) {
                    Text(
                        exchangeName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
            if (details.isNotBlank()) {
                Text(
                    details,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
