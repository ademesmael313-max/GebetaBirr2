package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
        modifier = modifier.animateContentSize(animationSpec = tween(220)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(directionColor.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (incoming) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                        contentDescription = null,
                        tint = directionColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        DateUtils.formatDateTime(transaction.timestampEpochMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "$amountSign${transaction.amount} ${transaction.asset}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = directionColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            transaction.secondaryAmount?.let { amount ->
                val secondarySign = if (transaction.secondaryIsIncoming == true) "+" else "−"
                Text(
                    "$secondarySign$amount ${transaction.secondaryAsset.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 48.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.crypto_activity_status, transaction.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    exchangeName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (details.isNotBlank()) {
                Text(
                    details,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
